package com.marrybye.worldclimatecontroller.common;

import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.gen.layer.GenLayer;
import net.minecraft.world.gen.layer.IntCache;

import com.marrybye.worldclimatecontroller.api.BiomeDescriptor;
import com.marrybye.worldclimatecontroller.api.BiomeRole;
import com.marrybye.worldclimatecontroller.api.BiomeSelectionEngine;
import com.marrybye.worldclimatecontroller.api.PlacementContext;
import com.marrybye.worldclimatecontroller.api.WorldClimate;

/**
 * Final biome layer for vanilla-style worlds. It reads the vanilla land/ocean/river/coast geography from the wrapped
 * layer and replaces every biome using WCC climate and the global descriptor registry.
 */
public class WccGenLayer extends GenLayer {

    private final long seed;

    public WccGenLayer(long seed, GenLayer parent) {
        super(seed);
        this.seed = seed;
        this.parent = parent;
    }

    @Override
    public int[] getInts(int areaX, int areaY, int areaWidth, int areaHeight) {
        int[] input = parent.getInts(areaX, areaY, areaWidth, areaHeight);
        int[] output = IntCache.getIntCache(areaWidth * areaHeight);
        WorldClimate climate = WorldClimate.forSeed(seed);
        float[] scratch = new float[2];
        for (int z = 0; z < areaHeight; z++) {
            for (int x = 0; x < areaWidth; x++) {
                int index = x + z * areaWidth;
                int sourceId = input[index];
                BiomeGenBase source = BiomeGenBase.getBiome(sourceId);
                if (source == null) {
                    output[index] = sourceId;
                    continue;
                }
                BiomeRole role = roleForSource(source);
                int blockX = (areaX + x) << 2;
                int blockZ = (areaY + z) << 2;
                climate.sampleClimate(blockX, blockZ, scratch);
                PlacementContext context = new PlacementContext(
                    seed,
                    VanillaBiomeDescriptors.DEFAULT_WORLD_TYPE,
                    role,
                    blockX,
                    blockZ,
                    scratch[0],
                    scratch[1],
                    PlacementContext.UNKNOWN_HEIGHT);
                BiomeDescriptor selected = BiomeSelectionEngine.select(context);
                output[index] = selected != null && selected.getBiome() != null ? selected.getBiome().biomeID
                    : sourceId;
            }
        }
        return output;
    }

    private static BiomeRole roleForSource(BiomeGenBase source) {
        if (source == BiomeGenBase.deepOcean) {
            return BiomeRole.DEEP_OCEAN;
        }
        if (source == BiomeGenBase.ocean || source == BiomeGenBase.frozenOcean) {
            return BiomeRole.OCEAN;
        }
        if (source == BiomeGenBase.river || source == BiomeGenBase.frozenRiver) {
            return BiomeRole.RIVER;
        }
        if (source == BiomeGenBase.beach || source == BiomeGenBase.coldBeach || source == BiomeGenBase.stoneBeach) {
            return BiomeRole.COAST;
        }
        return BiomeRole.LAND;
    }
}
