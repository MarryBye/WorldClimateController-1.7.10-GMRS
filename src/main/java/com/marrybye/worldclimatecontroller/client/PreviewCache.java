package com.marrybye.worldclimatecontroller.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import net.minecraft.world.biome.BiomeGenBase;

import com.marrybye.worldclimatecontroller.api.PreviewColumn;
import com.marrybye.worldclimatecontroller.api.PreviewDataSource;
import com.marrybye.worldclimatecontroller.api.WorldClimate;

/**
 * Lazily computes and caches preview cells on a background worker. The render thread only reads cached cells and queues
 * missing visible cells, so opening or panning the map never blocks on terrain/climate sampling.
 */
final class PreviewCache {

    private static final class Request {

        final int cellX;
        final int cellZ;
        final boolean region;
        final long key;

        Request(int cellX, int cellZ, boolean region, long key) {
            this.cellX = cellX;
            this.cellZ = cellZ;
            this.region = region;
            this.key = key;
        }
    }

    private final PreviewDataSource source;
    private final int regionSizeChunks;
    private final int seaLevel;
    private final WorldClimate climate;
    private final ConcurrentHashMap<Long, PreviewCell> chunkCache = new ConcurrentHashMap<Long, PreviewCell>();
    private final ConcurrentHashMap<Long, PreviewCell> regionCache = new ConcurrentHashMap<Long, PreviewCell>();
    private final Set<Long> pendingChunks = Collections.newSetFromMap(new ConcurrentHashMap<Long, Boolean>());
    private final Set<Long> pendingRegions = Collections.newSetFromMap(new ConcurrentHashMap<Long, Boolean>());
    private final LinkedBlockingQueue<Request> queue = new LinkedBlockingQueue<Request>();
    private final AtomicBoolean dirty = new AtomicBoolean(false);
    private final Thread worker;
    private volatile boolean running = true;

    PreviewCache(long seed, PreviewDataSource source, int regionSizeChunks) {
        this.source = source;
        this.regionSizeChunks = Math.max(1, regionSizeChunks);
        int sea = 63;
        try {
            sea = source.getSeaLevel();
        } catch (Throwable ignored) {}
        this.seaLevel = sea;
        this.climate = WorldClimate.forSeed(seed);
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

    int getPendingCount() {
        return pendingChunks.size() + pendingRegions.size();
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
        queue.offer(new Request(cellX, cellZ, region, key));
        return null;
    }

    /** Returns only a cached cell, without queueing work. Used for neighborhood relief shading. */
    PreviewCell getCached(int cellX, int cellZ, boolean region) {
        return (region ? regionCache : chunkCache).get(key(cellX, cellZ));
    }

    boolean consumeDirty() {
        return dirty.compareAndSet(true, false);
    }

    /** Drops queued cells after a large view jump so the worker starts on the new viewport immediately. */
    void clearPending() {
        Request request;
        while ((request = queue.poll()) != null) {
            (request.region ? pendingRegions : pendingChunks).remove(request.key);
        }
    }

    void close() {
        if (!running) {
            return;
        }
        running = false;
        worker.interrupt();
        queue.clear();
        pendingChunks.clear();
        pendingRegions.clear();
        chunkCache.clear();
        regionCache.clear();
    }

    private static long key(int cellX, int cellZ) {
        return (((long) cellX) << 32) | (cellZ & 0xFFFFFFFFL);
    }

    private void runWorker() {
        try {
            while (running) {
                Request request;
                try {
                    request = queue.poll(200L, TimeUnit.MILLISECONDS);
                } catch (InterruptedException interrupted) {
                    return;
                }
                if (request == null) {
                    continue;
                }
                Set<Long> pending = request.region ? pendingRegions : pendingChunks;
                if (!pending.contains(request.key)) {
                    continue;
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
        } finally {
            try {
                source.close();
            } catch (Throwable ignored) {}
        }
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

    private PreviewCell aggregate(int[] blockXs, int[] blockZs) {
        float[] scratch = new float[2];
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
            PreviewColumn column = source.sampleColumn(bx, bz);
            if (column == null) {
                continue;
            }
            climate.sampleClimate(bx, bz, scratch);
            float temp = scratch[0];
            float hum = scratch[1];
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
