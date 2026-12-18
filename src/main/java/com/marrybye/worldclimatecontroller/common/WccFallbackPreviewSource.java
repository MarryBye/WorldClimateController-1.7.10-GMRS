package com.marrybye.worldclimatecontroller.common;

import net.minecraft.world.biome.BiomeGenBase;

import com.marrybye.worldclimatecontroller.api.BiomeRole;
import com.marrybye.worldclimatecontroller.api.BiomeSelectionEngine;
import com.marrybye.worldclimatecontroller.api.PlacementContext;
import com.marrybye.worldclimatecontroller.api.PreviewColumn;
import com.marrybye.worldclimatecontroller.api.PreviewDataSource;
import com.marrybye.worldclimatecontroller.api.WorldClimate;

/**
 * Standalone WCC preview fallback used when no consumer mod provides terrain data. Temperature and humidity are the
 * real WCC climate map; the displayed biome is the WCC descriptor chosen for the column's land role and the height is
 * a representative vanilla biome height. This keeps {@code /wcc_preview} useful in vanilla/default worlds without
 * pulling any terrain mod classes into WCC.
 */
public final class WccFallbackPreviewSource implements PreviewDataSource {

    private final long seed;
    private final WorldClimate climate;
    private final int seaLevel = 63;

    public WccFallbackPreviewSource(long seed) {
        this.seed = seed;
        this.climate = WorldClimate.forSeed(seed);
    }

    @Override
    public PreviewColumn sampleColumn(int blockX, int blockZ) {
        float temperature = climate.getTemperature(blockX, blockZ);
        float humidity = climate.getHumidity(blockX, blockZ);
        PlacementContext context = new PlacementContext(
            seed,
            VanillaBiomeDescriptors.DEFAULT_WORLD_TYPE,
            BiomeRole.LAND,
            blockX,
            blockZ,
            temperature,
            humidity,
            PlacementContext.UNKNOWN_HEIGHT);
        BiomeGenBase biome = BiomeSelectionEngine.selectBiome(context);
        if (biome == null) {
            biome = BiomeGenBase.plains;
        }
        float variation = (climate.getPlacementVariation(blockX, blockZ) - 0.5F) * 2.0F;
        float height = seaLevel + biome.rootHeight * 24.0F + variation * (2.0F + biome.heightVariation * 16.0F);
        byte kind = height < seaLevel - 1.0F ? PreviewColumn.KIND_OCEAN
            : (height < seaLevel + 1.0F ? PreviewColumn.KIND_COAST : PreviewColumn.KIND_LAND);
        return new PreviewColumn(biome, height, kind);
    }

    @Override
    public int getSeaLevel() {
        return seaLevel;
    }

    @Override
    public void close() {}
}
