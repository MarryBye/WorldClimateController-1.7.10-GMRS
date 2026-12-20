package com.marrybye.worldclimatecontroller.common.preview;

import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.world.WorldType;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.gen.layer.GenLayer;
import net.minecraft.world.gen.layer.IntCache;

import com.marrybye.worldclimatecontroller.api.PreviewColumn;
import com.marrybye.worldclimatecontroller.api.PreviewDataSource;
import com.marrybye.worldclimatecontroller.catalog.BiomeCatalog;
import com.marrybye.worldclimatecontroller.catalog.BiomeRole;
import com.marrybye.worldclimatecontroller.catalog.BiomeRoles;
import com.marrybye.worldclimatecontroller.catalog.BiomeSelector;
import com.marrybye.worldclimatecontroller.catalog.GeneratorAdapter;
import com.marrybye.worldclimatecontroller.catalog.GeneratorAdapters;
import com.marrybye.worldclimatecontroller.catalog.GeneratorMode;
import com.marrybye.worldclimatecontroller.common.gen.LayerBuilder;
import com.marrybye.worldclimatecontroller.common.world.WorldSyncInfo;
import com.marrybye.worldclimatecontroller.core.ClimateMap;
import com.marrybye.worldclimatecontroller.core.PlacementField;

/**
 * WCC preview source backed by the real biome-selection stack for the synchronized world seed/type/parameters.
 *
 * <p>
 * In WRAP mode it builds the same vanilla stack with {@link LayerBuilder} wrapping only the base layer, so preview
 * biomes (including hills, shore, rivers, mutations and Voronoi zoom) match what the world will generate. In PASSIVE
 * mode it builds the raw unmodified stack and shows the actual source biomes. Sampling uses a bounded tile cache of
 * the final biome index layer: dense raster requests fill one 64x64-block tile on the second hit in that tile, while
 * sparse/zoomed-out requests sample individual blocks directly so a single coarse texel never pays for a whole tile.
 * The source never generates chunks. Barriers/terrain noise are not generated; heights shown in relief/height modes
 * are deterministic estimates from the final biome's rootHeight/heightVariation plus an illustrative relief field.
 */
public final class WccPreviewSource implements PreviewDataSource {

    private static final int SEA_LEVEL = 63;
    private static final int TILE_BITS = 7;
    private static final int TILE_SIZE = 1 << TILE_BITS;
    private static final int TILE_MASK = TILE_SIZE - 1;
    private static final int TILE_CACHE_LIMIT = 128;
    private static final int SINGLE_CACHE_LIMIT = 32768;
    private static final double RELIEF_SCALE_LARGE = 320.0D;
    private static final double RELIEF_SCALE_DETAIL = 110.0D;

    private final long seed;
    private final BiomeCatalog catalog;
    private final GenLayer indexLayer;
    private final ClimateMap wrapClimateMap;
    private final boolean wrapActive;
    private final Map<Long, int[]> tileCache = new LinkedHashMap<Long, int[]>(32, 0.75F, true) {

        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, int[]> eldest) {
            return size() > TILE_CACHE_LIMIT;
        }
    };
    private final Map<Long, Integer> singleCache = new LinkedHashMap<Long, Integer>(1024, 0.75F, true) {

        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, Integer> eldest) {
            return size() > SINGLE_CACHE_LIMIT;
        }
    };
    private long lastMissTile = Long.MIN_VALUE;

    public WccPreviewSource(WorldSyncInfo info, BiomeCatalog catalog) {
        this.seed = info.getSeed();
        this.catalog = catalog;
        WorldType type = WorldType.parseWorldType(info.getWorldTypeId());
        if (type == null) {
            type = WorldType.DEFAULT;
        }
        GeneratorAdapter adapter = GeneratorAdapters.select(type, seed);
        boolean modeWrap = info.getMode() == GeneratorMode.WRAP;
        LayerBuilder.BuiltLayers built = null;
        ClimateMap map = null;
        if (modeWrap && adapter != null && adapter.supports(type, seed)) {
            map = new ClimateMap(seed, 0, info.getClimateParams());
            BiomeSelector selector = new BiomeSelector(catalog, adapter, info.getBiomeRegionSize());
            built = LayerBuilder
                .buildWrapStack(seed, type, info.getWorldTypeId(), map, catalog, selector, adapter, null);
            if (!built.isInjected() || built.isForeignDetected()) {
                if (map != null) {
                    map.close();
                    map = null;
                }
                built = null;
            }
        }
        if (built == null) {
            built = LayerBuilder.buildStack(seed, type, GeneratorMode.PASSIVE, null, null);
            wrapActive = false;
        } else {
            wrapActive = true;
        }
        this.indexLayer = built.getIndexLayer();
        this.wrapClimateMap = map;
    }

    public boolean isWrapActive() {
        return wrapActive;
    }

    @Override
    public synchronized PreviewColumn sampleColumn(int blockX, int blockZ) {
        int tileX = Math.floorDiv(blockX, TILE_SIZE);
        int tileZ = Math.floorDiv(blockZ, TILE_SIZE);
        long tileKey = (((long) tileX) << 32) | (tileZ & 0xFFFFFFFFL);
        int biomeId;
        int[] tile = tileCache.get(tileKey);
        if (tile != null) {
            lastMissTile = Long.MIN_VALUE;
            int localX = blockX & TILE_MASK;
            int localZ = blockZ & TILE_MASK;
            biomeId = tile[localX + (localZ << TILE_BITS)];
        } else {
            long blockKey = (((long) blockX) << 32) | (blockZ & 0xFFFFFFFFL);
            Integer single = singleCache.get(blockKey);
            if (single != null) {
                biomeId = single.intValue();
                lastMissTile = tileKey;
            } else if (tileKey == lastMissTile) {
                IntCache.resetIntCache();
                int[] generated = indexLayer.getInts(tileX << TILE_BITS, tileZ << TILE_BITS, TILE_SIZE, TILE_SIZE);
                tile = generated.clone();
                IntCache.resetIntCache();
                tileCache.put(tileKey, tile);
                lastMissTile = Long.MIN_VALUE;
                int localX = blockX & TILE_MASK;
                int localZ = blockZ & TILE_MASK;
                biomeId = tile[localX + (localZ << TILE_BITS)];
            } else {
                IntCache.resetIntCache();
                int[] one = indexLayer.getInts(blockX, blockZ, 1, 1);
                biomeId = one[0];
                IntCache.resetIntCache();
                singleCache.put(blockKey, Integer.valueOf(biomeId));
                lastMissTile = tileKey;
            }
        }
        BiomeGenBase biome = BiomeGenBase.getBiome(biomeId);
        if (biome == null) {
            biome = BiomeGenBase.plains;
        }
        BiomeRole role = BiomeRoles.roleForSource(biome, catalog);
        float height = estimateHeight(biome, blockX, blockZ);
        return new PreviewColumn(biome, height, kindFor(role));
    }

    private float estimateHeight(BiomeGenBase biome, int blockX, int blockZ) {
        if (biome == null) {
            return SEA_LEVEL;
        }
        double base = SEA_LEVEL + biome.rootHeight * 20.0D;
        double variation = Math.max(0.02D, biome.heightVariation);
        double large = PlacementField
            .sample(seed ^ 0x51ED270B3A1F6C4DL, 1L, blockX / RELIEF_SCALE_LARGE, blockZ / RELIEF_SCALE_LARGE);
        double detail = PlacementField
            .sample(seed ^ 0x2C1B3C6D4E5F7081L, 2L, blockX / RELIEF_SCALE_DETAIL, blockZ / RELIEF_SCALE_DETAIL);
        double shape = (large - 0.5D) * 1.2D + (detail - 0.5D) * 0.6D;
        double value = base + shape * (2.0D + variation * 24.0D);
        if (value < 1.0D) {
            value = 1.0D;
        }
        if (value > 250.0D) {
            value = 250.0D;
        }
        return (float) value;
    }

    private static byte kindFor(BiomeRole role) {
        switch (role) {
            case DEEP_OCEAN:
                return PreviewColumn.KIND_DEEP_OCEAN;
            case OCEAN:
            case RIVER:
                return PreviewColumn.KIND_OCEAN;
            case COAST:
                return PreviewColumn.KIND_COAST;
            default:
                return PreviewColumn.KIND_LAND;
        }
    }

    @Override
    public int getSeaLevel() {
        return SEA_LEVEL;
    }

    @Override
    public synchronized void close() {
        tileCache.clear();
        singleCache.clear();
        lastMissTile = Long.MIN_VALUE;
        if (wrapClimateMap != null) {
            wrapClimateMap.close();
        }
    }
}
