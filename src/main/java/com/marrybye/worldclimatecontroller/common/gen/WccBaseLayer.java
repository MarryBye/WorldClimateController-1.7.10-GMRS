package com.marrybye.worldclimatecontroller.common.gen;

import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.gen.layer.GenLayer;
import net.minecraft.world.gen.layer.IntCache;

import com.marrybye.worldclimatecontroller.catalog.SelectionResult;
import com.marrybye.worldclimatecontroller.common.UnknownBiomeReporter;

/**
 * Wraps only the vanilla base biome selection step (the value returned by {@code WorldType.getBiomeLayer}). The
 * downstream vanilla layers ({@code GenLayerHills}, {@code GenLayerRareBiome}, {@code GenLayerShore},
 * {@code GenLayerRiverMix}, zooms and {@code GenLayerVoronoiZoom}) stay untouched and run over this layer's output.
 *
 * <p>
 * Coordinate note: this layer runs at the base selection resolution, before the vanilla zoom loop and
 * {@code GenLayerVoronoiZoom}. In vanilla 1.7.10 a coordinate unit of this layer is 64 blocks for default/amplified
 * worlds and 256 blocks for large biomes; {@link LayerBuilder} derives the exact cell size from the zoom layers in the
 * stack and passes it to this layer so climate and placement fields are sampled at real world coordinates.
 */
public final class WccBaseLayer extends GenLayer {

    private static final int SELECTION_CACHE_LIMIT = 65536;

    private final long worldSeed;
    private final LayerSelectionContext context;
    private final int cellSizeBlocks;
    /**
     * Bounded per-layer cache of already selected base cells. Preview sampling and worldgen border queries revisit
     * the same 64/256-block base cells repeatedly through the zoom chains; caching the deterministic selection result
     * removes that redundant descriptor/placement-field work without changing any output.
     */
    private final ConcurrentHashMap<Long, Integer> selectionCache = new ConcurrentHashMap<Long, Integer>();

    /**
     * @param cellSizeBlocks world blocks per coordinate unit of this base layer. The base selection step (before the
     *                       downstream hills/shore/zoom stack) works at 64-block cells in default world types on
     *                       vanilla 1.7.10; the exact value is derived by {@link LayerBuilder} from the zoom layers
     *                       above the base layer (for example 256 blocks in large biomes).
     */
    public WccBaseLayer(long seed, GenLayer originalBaseLayer, LayerSelectionContext context, int cellSizeBlocks) {
        super(seed);
        this.worldSeed = seed;
        this.parent = originalBaseLayer;
        this.context = context;
        this.cellSizeBlocks = cellSizeBlocks <= 0 ? 64 : cellSizeBlocks;
    }

    public LayerSelectionContext getContext() {
        return context;
    }

    public int getCellSizeBlocks() {
        return cellSizeBlocks;
    }

    @Override
    public int[] getInts(int areaX, int areaY, int areaWidth, int areaHeight) {
        int[] input = parent.getInts(areaX, areaY, areaWidth, areaHeight);
        int[] output = IntCache.getIntCache(areaWidth * areaHeight);
        for (int z = 0; z < areaHeight; z++) {
            int cellZ = areaY + z;
            int blockZ = cellZ * cellSizeBlocks;
            for (int x = 0; x < areaWidth; x++) {
                int index = x + z * areaWidth;
                int sourceId = input[index];
                int cellX = areaX + x;
                int blockX = cellX * cellSizeBlocks;
                long cacheKey = cacheKey(cellX, cellZ, sourceId);
                Integer cached = selectionCache.get(Long.valueOf(cacheKey));
                if (cached != null) {
                    output[index] = cached.intValue();
                    continue;
                }
                BiomeGenBase source = BiomeGenBase.getBiome(sourceId);
                SelectionResult selection = context.select(source, blockX, blockZ);
                BiomeGenBase replacement = selection == null ? null : selection.getBiome();
                if (replacement == null) {
                    replacement = source;
                }
                if (replacement == null) {
                    output[index] = sourceId;
                    continue;
                }
                if (source == null) {
                    UnknownBiomeReporter.reportUnknown(null, sourceId, replacement);
                } else if (!context.getCatalog()
                    .supports(source) && (selection == null || !selection.isVanillaFallback())) {
                        UnknownBiomeReporter.reportUnknown(source, sourceId, replacement);
                    }
                int replacementId = replacement.biomeID;
                if (selectionCache.size() >= SELECTION_CACHE_LIMIT) {
                    selectionCache.clear();
                }
                selectionCache.put(Long.valueOf(cacheKey), Integer.valueOf(replacementId));
                output[index] = replacementId;
            }
        }
        return output;
    }

    public long getWorldSeed() {
        return worldSeed;
    }

    private static long cacheKey(int cellX, int cellZ, int sourceId) {
        long h = (((long) cellX) << 32) | (cellZ & 0xFFFFFFFFL);
        h ^= ((long) sourceId * 0x9E3779B97F4A7C15L);
        h ^= h >>> 33;
        h *= 0xFF51AFD7ED558CCDL;
        h ^= h >>> 33;
        return h;
    }
}
