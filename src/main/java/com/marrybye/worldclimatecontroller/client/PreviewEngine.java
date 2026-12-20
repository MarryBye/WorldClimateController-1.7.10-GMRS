package com.marrybye.worldclimatecontroller.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;

import net.minecraft.world.biome.BiomeGenBase;

import com.marrybye.mbui.ui.UiChunkMap;
import com.marrybye.worldclimatecontroller.Config;
import com.marrybye.worldclimatecontroller.api.PreviewColumn;
import com.marrybye.worldclimatecontroller.api.PreviewDataSource;
import com.marrybye.worldclimatecontroller.catalog.GeneratorMode;
import com.marrybye.worldclimatecontroller.common.world.WorldSyncInfo;
import com.marrybye.worldclimatecontroller.core.ClimateMap;
import com.marrybye.worldclimatecontroller.core.ClimateParams;
import com.marrybye.worldclimatecontroller.core.ClimateRules;

/**
 * Single background worker for the WCC preview screen. It computes aggregated chunk/region cells for the selected
 * info cell and builds fixed-resolution, world-anchored rasters for the world map and region map. Raster generations
 * are sliced by rows so cell info requests stay responsive and a new camera/mode cancels the previous raster.
 *
 * <p>
 * Temperature and humidity are read from the canonical {@link ClimateMap} for WRAP/NATIVE previews and from the
 * sampled vanilla biome metadata for PASSIVE previews. Column samples are cached in a bounded per-screen LRU so mode
 * changes and overlapping views do not re-run the provider source.
 */
final class PreviewEngine {

    /** World-anchored raster request. {@code groupTag} lets the screen keep old rasters only for the same view. */
    static final class RasterSpec {

        final long groupTag;
        final PreviewMode mode;
        final int width;
        final int height;
        final double minChunkX;
        final double minChunkZ;
        final double maxChunkX;
        final double maxChunkZ;
        final double minBlockX;
        final double minBlockZ;
        final double blocksPerTexelX;
        final double blocksPerTexelZ;

        RasterSpec(long groupTag, PreviewMode mode, int width, int height, double minChunkX, double minChunkZ,
            double maxChunkX, double maxChunkZ) {
            this.groupTag = groupTag;
            this.mode = mode;
            this.width = Math.max(1, width);
            this.height = Math.max(1, height);
            this.minChunkX = minChunkX;
            this.minChunkZ = minChunkZ;
            this.maxChunkX = maxChunkX;
            this.maxChunkZ = maxChunkZ;
            this.minBlockX = minChunkX * 16.0D;
            this.minBlockZ = minChunkZ * 16.0D;
            this.blocksPerTexelX = Math.max(0.01D, (maxChunkX - minChunkX) * 16.0D / this.width);
            this.blocksPerTexelZ = Math.max(0.01D, (maxChunkZ - minChunkZ) * 16.0D / this.height);
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof RasterSpec)) {
                return false;
            }
            RasterSpec spec = (RasterSpec) other;
            return groupTag == spec.groupTag && mode == spec.mode
                && width == spec.width
                && height == spec.height
                && Double.compare(minChunkX, spec.minChunkX) == 0
                && Double.compare(minChunkZ, spec.minChunkZ) == 0
                && Double.compare(maxChunkX, spec.maxChunkX) == 0
                && Double.compare(maxChunkZ, spec.maxChunkZ) == 0;
        }

        @Override
        public int hashCode() {
            int result = Long.hashCode(groupTag);
            result = 31 * result + (mode == null ? 0 : mode.hashCode());
            result = 31 * result + width;
            result = 31 * result + height;
            result = 31 * result + Double.hashCode(minChunkX);
            result = 31 * result + Double.hashCode(minChunkZ);
            result = 31 * result + Double.hashCode(maxChunkX);
            result = 31 * result + Double.hashCode(maxChunkZ);
            return result;
        }
    }

    private static final class CellRequest {

        final int cellX;
        final int cellZ;
        final boolean region;
        final long key;

        CellRequest(int cellX, int cellZ, boolean region, long key) {
            this.cellX = cellX;
            this.cellZ = cellZ;
            this.region = region;
            this.key = key;
        }
    }

    private static final int RASTER_SLICE_ROWS = 2;
    private static final int COLUMN_CACHE_LIMIT = 65536;

    private final PreviewDataSource source;
    private final int regionSizeChunks;
    private final int seaLevel;
    private final ClimateMap climateMap;
    private final ConcurrentHashMap<Long, PreviewCell> chunkCache = new ConcurrentHashMap<Long, PreviewCell>();
    private final ConcurrentHashMap<Long, PreviewCell> regionCache = new ConcurrentHashMap<Long, PreviewCell>();
    private final Set<Long> pendingChunks = Collections.newSetFromMap(new ConcurrentHashMap<Long, Boolean>());
    private final Set<Long> pendingRegions = Collections.newSetFromMap(new ConcurrentHashMap<Long, Boolean>());
    private final ConcurrentLinkedQueue<CellRequest> cellQueue = new ConcurrentLinkedQueue<CellRequest>();
    private final Map<RasterSpec, UiChunkMap.RasterLayer> rasterCache = new LinkedHashMap<RasterSpec, UiChunkMap.RasterLayer>(
        4,
        0.75F,
        true) {

        @Override
        protected boolean removeEldestEntry(Map.Entry<RasterSpec, UiChunkMap.RasterLayer> eldest) {
            return size() > 3;
        }
    };
    private final Map<Long, PreviewColumn> columnCache = new LinkedHashMap<Long, PreviewColumn>(1024, 0.75F, true) {

        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, PreviewColumn> eldest) {
            return size() > COLUMN_CACHE_LIMIT;
        }
    };
    private final AtomicBoolean dirty = new AtomicBoolean(false);
    private final Object wakeLock = new Object();
    private final Thread worker;
    private volatile boolean running = true;

    private volatile RasterSpec desiredSpec;
    private volatile RasterSpec readySpec;
    private volatile UiChunkMap.RasterLayer readyRaster;
    private volatile boolean rasterGenerating;
    private volatile int rasterProgress;

    // Worker-thread state.
    private RasterSpec activeSpec;
    private RasterSpec completedSpec;
    private int[] rasterColors;
    private float[] rasterHeights;
    private int rasterRow;
    private final double[] climateScratch = new double[2];

    PreviewEngine(long seed, PreviewDataSource source, int regionSizeChunks) {
        this(syntheticInfo(seed), source, regionSizeChunks);
    }

    PreviewEngine(WorldSyncInfo info, PreviewDataSource source, int regionSizeChunks) {
        this.source = source;
        this.regionSizeChunks = Math.max(1, regionSizeChunks);
        WorldSyncInfo effectiveInfo = info != null ? info : syntheticInfo(0L);
        int sea = 63;
        try {
            sea = source.getSeaLevel();
        } catch (Throwable ignored) {}
        this.seaLevel = sea;
        GeneratorMode mode = effectiveInfo.getMode();
        this.climateMap = mode == GeneratorMode.WRAP || mode == GeneratorMode.NATIVE
            ? new ClimateMap(effectiveInfo.getSeed(), 0, effectiveInfo.getClimateParams())
            : null;
        this.worker = new Thread(new Runnable() {

            @Override
            public void run() {
                runWorker();
            }
        }, "WCC-Preview-Worker");
        this.worker.setDaemon(true);
        this.worker.setPriority(Thread.NORM_PRIORITY - 1);
        this.worker.start();
    }

    private static WorldSyncInfo syntheticInfo(long seed) {
        int variation = Math.max(1, Math.min(100, Config.climateVariation));
        int regionSize = Math.max(100, Math.min(4000, Config.biomeRegionSize));
        return new WorldSyncInfo(
            seed,
            "default",
            GeneratorMode.WRAP,
            ClimateParams.CURRENT_ALGORITHM_VERSION,
            variation,
            regionSize,
            "",
            "preview-synthetic",
            false);
    }

    /** Returns the cached cell or queues it for generation and returns {@code null}. */
    PreviewCell getOrRequest(int cellX, int cellZ, boolean region) {
        ConcurrentHashMap<Long, PreviewCell> cache = region ? regionCache : chunkCache;
        long key = key(cellX, cellZ);
        PreviewCell cached = cache.get(key);
        if (cached != null) {
            return cached;
        }
        Set<Long> pending = region ? pendingRegions : pendingChunks;
        if (!pending.add(key)) {
            return cache.get(key);
        }
        if (!running) {
            pending.remove(key);
            return PreviewCell.error("Preview worker is closed", seaLevel);
        }
        cellQueue.offer(new CellRequest(cellX, cellZ, region, key));
        wakeWorker();
        return null;
    }

    void requestRaster(RasterSpec spec) {
        RasterSpec current = desiredSpec;
        if (spec == null ? current == null : spec.equals(current)) {
            return;
        }
        desiredSpec = spec;
        wakeWorker();
    }

    UiChunkMap.RasterLayer getReadyRaster() {
        return readyRaster;
    }

    long getReadyRasterGroupTag() {
        RasterSpec spec = readySpec;
        return spec == null ? Long.MIN_VALUE : spec.groupTag;
    }

    boolean isRasterGenerating() {
        return rasterGenerating;
    }

    int getRasterProgressPercent() {
        return rasterProgress;
    }

    boolean consumeDirty() {
        return dirty.compareAndSet(true, false);
    }

    double temperatureAt(int blockX, int blockZ, PreviewColumn column) {
        if (climateMap != null) {
            return climateMap.getTemperature(blockX, blockZ);
        }
        if (column != null && column.getBiome() != null) {
            return ClimateRules.vanillaBiomeTemperatureToWcc(column.getBiome().temperature);
        }
        return 0.0D;
    }

    double humidityAt(int blockX, int blockZ, PreviewColumn column) {
        if (climateMap != null) {
            return climateMap.getHumidity(blockX, blockZ);
        }
        if (column != null && column.getBiome() != null) {
            return ClimateRules.vanillaRainfallToHumidity(column.getBiome().rainfall);
        }
        return 0.0D;
    }

    void close() {
        if (!running) {
            return;
        }
        running = false;
        worker.interrupt();
        synchronized (wakeLock) {
            wakeLock.notifyAll();
        }
        cellQueue.clear();
        pendingChunks.clear();
        pendingRegions.clear();
        chunkCache.clear();
        regionCache.clear();
        columnCache.clear();
        readyRaster = null;
        readySpec = null;
        if (climateMap != null) {
            climateMap.close();
        }
    }

    private void wakeWorker() {
        synchronized (wakeLock) {
            wakeLock.notifyAll();
        }
    }

    private static long key(int cellX, int cellZ) {
        return (((long) cellX) << 32) | (cellZ & 0xFFFFFFFFL);
    }

    private void runWorker() {
        try {
            while (running) {
                boolean worked = false;
                for (int i = 0; i < 8; i++) {
                    CellRequest request = cellQueue.poll();
                    if (request == null) {
                        break;
                    }
                    processCell(request);
                    worked = true;
                }
                if (!running) {
                    return;
                }
                RasterSpec spec = desiredSpec;
                if (spec == null) {
                    if (activeSpec != null) {
                        activeSpec = null;
                        rasterGenerating = false;
                    }
                } else if (spec.equals(completedSpec)) {
                    if (activeSpec != null) {
                        activeSpec = null;
                        rasterGenerating = false;
                    }
                } else {
                    if (activeSpec == null || !activeSpec.equals(spec)) {
                        UiChunkMap.RasterLayer cached = rasterCache.get(spec);
                        if (cached != null) {
                            readyRaster = cached;
                            readySpec = spec;
                            completedSpec = spec;
                            activeSpec = null;
                            rasterGenerating = false;
                            rasterProgress = 100;
                            dirty.set(true);
                            worked = true;
                        } else {
                            startRaster(spec);
                        }
                    }
                    if (activeSpec != null) {
                        int sliceRows = Math.min(RASTER_SLICE_ROWS, activeSpec.height - rasterRow);
                        boolean aborted = false;
                        for (int row = 0; row < sliceRows; row++) {
                            if (!running) {
                                return;
                            }
                            RasterSpec latest = desiredSpec;
                            if (latest == null || !latest.equals(activeSpec)) {
                                aborted = true;
                                break;
                            }
                            generateRasterRow(activeSpec, rasterRow);
                            rasterRow++;
                        }
                        if (aborted) {
                            activeSpec = null;
                            rasterGenerating = false;
                        } else {
                            rasterProgress = activeSpec.height <= 0 ? 100
                                : Math.min(100, rasterRow * 100 / activeSpec.height);
                            if (rasterRow >= activeSpec.height) {
                                finishRaster(activeSpec);
                            }
                            worked = true;
                        }
                    }
                }
                if (!worked) {
                    synchronized (wakeLock) {
                        if (!running) {
                            return;
                        }
                        boolean pendingWork = !cellQueue.isEmpty()
                            || (desiredSpec != null && !desiredSpec.equals(completedSpec));
                        if (!pendingWork) {
                            wakeLock.wait(120L);
                        }
                    }
                }
            }
        } catch (InterruptedException ignored) {
            // Screen closed or worker interrupted.
        } finally {
            try {
                source.close();
            } catch (Throwable ignored) {}
        }
    }

    private void processCell(CellRequest request) {
        Set<Long> pending = request.region ? pendingRegions : pendingChunks;
        if (!pending.contains(request.key)) {
            return;
        }
        PreviewCell cell;
        try {
            cell = computeCell(request.cellX, request.cellZ, request.region);
        } catch (Throwable throwable) {
            String message = throwable.getMessage();
            cell = PreviewCell.error(
                message == null ? throwable.getClass()
                    .getSimpleName() : message,
                seaLevel);
        }
        if (!running) {
            return;
        }
        ConcurrentHashMap<Long, PreviewCell> cache = request.region ? regionCache : chunkCache;
        cache.put(request.key, cell);
        pending.remove(request.key);
        dirty.set(true);
    }

    private void startRaster(RasterSpec spec) {
        activeSpec = spec;
        rasterRow = 0;
        rasterProgress = 0;
        int count = spec.width * spec.height;
        rasterColors = new int[count];
        rasterHeights = spec.mode == PreviewMode.RELIEF ? new float[count] : null;
        rasterGenerating = true;
    }

    private void generateRasterRow(RasterSpec spec, int row) {
        int width = spec.width;
        int baseIndex = row * width;
        double blockZ = spec.minBlockZ + (row + 0.5D) * spec.blocksPerTexelZ;
        int wz = clampCoordinate(blockZ);
        for (int col = 0; col < width; col++) {
            double blockX = spec.minBlockX + (col + 0.5D) * spec.blocksPerTexelX;
            int wx = clampCoordinate(blockX);
            int index = baseIndex + col;
            PreviewColumn column = sampleColumn(wx, wz);
            if (column == null) {
                rasterColors[index] = PreviewPalette.placeholderColor();
                if (rasterHeights != null) {
                    rasterHeights[index] = seaLevel;
                }
                continue;
            }
            float temperature = sampleTemperature(wx, wz, column);
            float height = column.getHeight();
            if (Float.isNaN(height) || Float.isInfinite(height)) {
                height = seaLevel;
            }
            if (rasterHeights != null) {
                rasterHeights[index] = height;
            }
            rasterColors[index] = PreviewPalette.colorForSample(
                column.getBiome(),
                temperature,
                height,
                column.getRegionKind(),
                seaLevel,
                spec.mode,
                1.0F);
        }
    }

    private PreviewColumn sampleColumn(int wx, int wz) {
        long sampleKey = key(wx, wz);
        PreviewColumn cached = columnCache.get(sampleKey);
        if (cached != null) {
            return cached;
        }
        PreviewColumn column;
        try {
            column = source.sampleColumn(wx, wz);
        } catch (Throwable throwable) {
            column = null;
        }
        if (column != null) {
            columnCache.put(sampleKey, column);
        }
        return column;
    }

    private float sampleTemperature(int wx, int wz, PreviewColumn column) {
        if (climateMap != null) {
            return (float) climateMap.getTemperature(wx, wz);
        }
        if (column != null && column.getBiome() != null) {
            return (float) ClimateRules.vanillaBiomeTemperatureToWcc(column.getBiome().temperature);
        }
        return 0.0F;
    }

    private void sampleClimate(int wx, int wz, PreviewColumn column) {
        if (climateMap != null) {
            climateMap.sampleClimate(wx, wz, climateScratch);
            return;
        }
        if (column != null && column.getBiome() != null) {
            climateScratch[0] = ClimateRules.vanillaBiomeTemperatureToWcc(column.getBiome().temperature);
            climateScratch[1] = ClimateRules.vanillaRainfallToHumidity(column.getBiome().rainfall);
            return;
        }
        climateScratch[0] = 0.0D;
        climateScratch[1] = 0.0D;
    }

    private void finishRaster(RasterSpec spec) {
        if (spec.mode == PreviewMode.RELIEF && rasterHeights != null) {
            int width = spec.width;
            int height = spec.height;
            for (int row = 0; row < height; row++) {
                int rowUp = Math.max(0, row - 1);
                int rowDown = Math.min(height - 1, row + 1);
                for (int col = 0; col < width; col++) {
                    int colLeft = Math.max(0, col - 1);
                    int colRight = Math.min(width - 1, col + 1);
                    int index = row * width + col;
                    float west = rasterHeights[row * width + colLeft];
                    float east = rasterHeights[row * width + colRight];
                    float north = rasterHeights[rowUp * width + col];
                    float south = rasterHeights[rowDown * width + col];
                    float dx = (west - east) / (2.0F * (float) spec.blocksPerTexelX);
                    float dz = (north - south) / (2.0F * (float) spec.blocksPerTexelZ);
                    float shade = clamp(1.0F + dx * 2.2F + dz * 1.6F, 0.72F, 1.28F);
                    rasterColors[index] = PreviewPalette.applyShade(rasterColors[index], shade);
                }
            }
        }
        UiChunkMap.RasterLayer layer = new UiChunkMap.RasterLayer(
            rasterColors,
            spec.width,
            spec.height,
            spec.minChunkX,
            spec.minChunkZ,
            spec.maxChunkX,
            spec.maxChunkZ);
        rasterCache.put(spec, layer);
        readyRaster = layer;
        readySpec = spec;
        completedSpec = spec;
        activeSpec = null;
        rasterColors = null;
        rasterHeights = null;
        rasterGenerating = false;
        rasterProgress = 100;
        dirty.set(true);
    }

    private PreviewCell computeCell(int cellX, int cellZ, boolean region) {
        int[] blockXs;
        int[] blockZs;
        if (region) {
            int width = regionSizeChunks * 16;
            int grid = 5;
            blockXs = new int[grid * grid];
            blockZs = new int[grid * grid];
            long baseX = (long) cellX * width;
            long baseZ = (long) cellZ * width;
            int index = 0;
            for (int gz = 0; gz < grid; gz++) {
                int bz = clampBlock(baseZ + (long) Math.floor((gz + 0.5D) * width / grid));
                for (int gx = 0; gx < grid; gx++) {
                    blockXs[index] = clampBlock(baseX + (long) Math.floor((gx + 0.5D) * width / grid));
                    blockZs[index] = bz;
                    index++;
                }
            }
        } else {
            long baseX = (long) cellX * 16L;
            long baseZ = (long) cellZ * 16L;
            int[] offsets = { 4, 12 };
            blockXs = new int[4];
            blockZs = new int[4];
            int index = 0;
            for (int oz = 0; oz < 2; oz++) {
                for (int ox = 0; ox < 2; ox++) {
                    blockXs[index] = clampBlock(baseX + offsets[ox]);
                    blockZs[index] = clampBlock(baseZ + offsets[oz]);
                    index++;
                }
            }
        }
        return aggregate(blockXs, blockZs);
    }

    private static int clampBlock(long value) {
        if (value > 29000000L) {
            return 29000000;
        }
        if (value < -29000000L) {
            return -29000000;
        }
        return (int) value;
    }

    private static int clampCoordinate(double value) {
        if (value >= 29000000.0D) {
            return 29000000;
        }
        if (value <= -29000000.0D) {
            return -29000000;
        }
        return (int) Math.floor(value);
    }

    private static float clamp(float value, float min, float max) {
        return value < min ? min : (value > max ? max : value);
    }

    private PreviewCell aggregate(int[] blockXs, int[] blockZs) {
        Map<BiomeGenBase, int[]> biomeCounts = new IdentityHashMap<BiomeGenBase, int[]>();
        int[] kindCounts = new int[4];
        int samples = 0;
        float sumTemp = 0.0F;
        float minTemp = Float.MAX_VALUE;
        float maxTemp = -Float.MAX_VALUE;
        float sumHum = 0.0F;
        float minHum = Float.MAX_VALUE;
        float maxHum = -Float.MAX_VALUE;
        float sumHeight = 0.0F;
        float minHeight = Float.MAX_VALUE;
        float maxHeight = -Float.MAX_VALUE;

        for (int i = 0; i < blockXs.length; i++) {
            int bx = blockXs[i];
            int bz = blockZs[i];
            PreviewColumn column = sampleColumn(bx, bz);
            if (column == null) {
                continue;
            }
            sampleClimate(bx, bz, column);
            float temp = (float) climateScratch[0];
            float hum = (float) climateScratch[1];
            float height = column.getHeight();
            if (Float.isNaN(height) || Float.isInfinite(height)) {
                height = seaLevel;
            }
            BiomeGenBase biome = column.getBiome();
            if (biome != null) {
                int[] count = biomeCounts.get(biome);
                if (count == null) {
                    biomeCounts.put(biome, new int[] { 1 });
                } else {
                    count[0]++;
                }
            }
            int kind = column.getRegionKind();
            if (kind < 0 || kind > 3) {
                kind = 3;
            }
            kindCounts[kind]++;
            samples++;
            sumTemp += temp;
            minTemp = Math.min(minTemp, temp);
            maxTemp = Math.max(maxTemp, temp);
            sumHum += hum;
            minHum = Math.min(minHum, hum);
            maxHum = Math.max(maxHum, hum);
            sumHeight += height;
            minHeight = Math.min(minHeight, height);
            maxHeight = Math.max(maxHeight, height);
        }
        if (samples == 0) {
            return PreviewCell.error("No preview samples returned", seaLevel);
        }

        List<PreviewCell.BiomeShare> shares = new ArrayList<PreviewCell.BiomeShare>(biomeCounts.size());
        for (Map.Entry<BiomeGenBase, int[]> entry : biomeCounts.entrySet()) {
            int count = entry.getValue()[0];
            shares.add(new PreviewCell.BiomeShare(entry.getKey(), count, count / (float) samples));
        }
        Collections.sort(shares, new Comparator<PreviewCell.BiomeShare>() {

            @Override
            public int compare(PreviewCell.BiomeShare left, PreviewCell.BiomeShare right) {
                int byCount = Integer.compare(right.count, left.count);
                if (byCount != 0) {
                    return byCount;
                }
                int leftId = left.biome == null ? Integer.MAX_VALUE : left.biome.biomeID;
                int rightId = right.biome == null ? Integer.MAX_VALUE : right.biome.biomeID;
                return Integer.compare(leftId, rightId);
            }
        });

        int dominantKind = 3;
        int bestKindCount = -1;
        for (int kind = 0; kind < kindCounts.length; kind++) {
            if (kindCounts[kind] > bestKindCount) {
                bestKindCount = kindCounts[kind];
                dominantKind = kind;
            }
        }
        float waterFraction = (kindCounts[PreviewColumn.KIND_DEEP_OCEAN] + kindCounts[PreviewColumn.KIND_OCEAN])
            / (float) samples;

        return new PreviewCell(
            shares,
            samples,
            sumTemp / samples,
            minTemp,
            maxTemp,
            sumHum / samples,
            minHum,
            maxHum,
            sumHeight / samples,
            minHeight,
            maxHeight,
            (byte) dominantKind,
            waterFraction,
            seaLevel,
            null);
    }
}
