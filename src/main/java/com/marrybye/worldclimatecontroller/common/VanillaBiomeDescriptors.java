package com.marrybye.worldclimatecontroller.common;

import net.minecraft.world.biome.BiomeGenBase;

import com.marrybye.worldclimatecontroller.api.BiomeDescriptor;
import com.marrybye.worldclimatecontroller.api.BiomeRegistry;
import com.marrybye.worldclimatecontroller.api.BiomeRole;

/** Registers vanilla 1.7.10 biomes as built-in WCC descriptors for default overworld generation. */
public final class VanillaBiomeDescriptors {

    public static final String DEFAULT_WORLD_TYPE = "default";

    private VanillaBiomeDescriptors() {}

    public static void registerVanilla() {
        // Water roles. Priorities stay at zero; Aqua/RWG water descriptors can claim ownership with positive priority.
        water(BiomeGenBase.ocean, 0.35F, 0.35F, 2, 4);
        water(BiomeGenBase.deepOcean, 1.0F, 0.65F, 2, 4);
        water(BiomeGenBase.frozenOcean, 1.0F, 1.0F, 0, 0);
        river(BiomeGenBase.river, 1.0F, 1, 4);
        river(BiomeGenBase.frozenRiver, 1.0F, 0, 0);

        // Coasts and beaches.
        coast(BiomeGenBase.beach, 1.0F, 2, 4);
        coast(BiomeGenBase.coldBeach, 1.0F, 0, 2);
        coast(BiomeGenBase.stoneBeach, 0.6F, 1, 3);

        // Frozen / Band 0.
        land(BiomeGenBase.icePlains, 1.0F, 0, 0);
        land(BiomeGenBase.iceMountains, 0.6F, 0, 0);
        land(BiomeGenBase.coldTaiga, 0.9F, 0, 1);
        land(BiomeGenBase.coldTaigaHills, 0.7F, 0, 1);

        // Cold / Band 1 (shared with the colder temperate edge).
        land(BiomeGenBase.taiga, 1.0F, 1, 2);
        land(BiomeGenBase.taigaHills, 0.8F, 1, 2);
        land(BiomeGenBase.megaTaiga, 0.5F, 1, 2);
        land(BiomeGenBase.megaTaigaHills, 0.5F, 1, 2);
        land(BiomeGenBase.extremeHills, 0.8F, 1, 2);
        land(BiomeGenBase.extremeHillsPlus, 0.5F, 1, 2);
        land(BiomeGenBase.extremeHillsEdge, 0.4F, 1, 2);

        // Temperate / Band 2.
        land(BiomeGenBase.plains, 1.0F, 2, 3);
        land(BiomeGenBase.forest, 1.0F, 2, 3);
        land(BiomeGenBase.forestHills, 0.8F, 2, 3);
        land(BiomeGenBase.birchForest, 0.8F, 2, 3);
        land(BiomeGenBase.birchForestHills, 0.6F, 2, 3);
        BiomeDescriptor roofed = land(BiomeGenBase.roofedForest, 0.55F, 2, 3);
        if (roofed != null) roofed.humidity(-0.15F, 1.0F);
        BiomeDescriptor swamp = land(BiomeGenBase.swampland, 0.6F, 2, 3);
        if (swamp != null) swamp.humidity(-0.05F, 1.0F);

        // Warm / Band 3.
        BiomeDescriptor jungle = land(BiomeGenBase.jungle, 1.0F, 3, 3);
        if (jungle != null) jungle.humidity(-0.10F, 1.0F);
        BiomeDescriptor jungleHills = land(BiomeGenBase.jungleHills, 0.8F, 3, 3);
        if (jungleHills != null) jungleHills.humidity(-0.10F, 1.0F);
        BiomeDescriptor jungleEdge = land(BiomeGenBase.jungleEdge, 0.5F, 3, 3);
        if (jungleEdge != null) jungleEdge.humidity(-0.15F, 1.0F);
        land(BiomeGenBase.savanna, 0.8F, 3, 4);
        land(BiomeGenBase.savannaPlateau, 0.5F, 3, 4);

        // Hot / Band 4.
        humidityLand(BiomeGenBase.desert, 1.0F, 4, 4, -1.0F, -0.05F);
        humidityLand(BiomeGenBase.desertHills, 0.8F, 4, 4, -1.0F, -0.05F);
        humidityLand(BiomeGenBase.mesa, 0.7F, 4, 4, -1.0F, 0.0F);
        humidityLand(BiomeGenBase.mesaPlateau, 0.5F, 4, 4, -1.0F, 0.0F);
        humidityLand(BiomeGenBase.mesaPlateau_F, 0.5F, 4, 4, -1.0F, 0.0F);

        // Rare but valid temperate-to-hot islands.
        if (BiomeGenBase.mushroomIsland != null) {
            BiomeRegistry.register(
                new BiomeDescriptor(BiomeGenBase.mushroomIsland, "minecraft").roles(BiomeRole.LAND)
                    .temperatureBands(2, 4)
                    .weight(0.04F)
                    .worldTypes(DEFAULT_WORLD_TYPE));
        }
        if (BiomeGenBase.mushroomIslandShore != null) {
            coast(BiomeGenBase.mushroomIslandShore, 0.04F, 2, 4);
        }
    }

    private static void water(BiomeGenBase biome, float oceanWeight, float deepWeight, int minBand, int maxBand) {
        if (biome == null) return;
        BiomeRegistry.register(
            new BiomeDescriptor(biome, "minecraft").roles(BiomeRole.OCEAN)
                .temperatureBands(minBand, maxBand)
                .weight(oceanWeight)
                .worldTypes(DEFAULT_WORLD_TYPE));
        BiomeRegistry.register(
            new BiomeDescriptor(biome, "minecraft").roles(BiomeRole.DEEP_OCEAN)
                .temperatureBands(minBand, maxBand)
                .weight(deepWeight)
                .worldTypes(DEFAULT_WORLD_TYPE));
    }

    private static void river(BiomeGenBase biome, float weight, int minBand, int maxBand) {
        if (biome == null) return;
        BiomeRegistry.register(
            new BiomeDescriptor(biome, "minecraft").roles(BiomeRole.RIVER)
                .temperatureBands(minBand, maxBand)
                .weight(weight)
                .worldTypes(DEFAULT_WORLD_TYPE));
    }

    private static void coast(BiomeGenBase biome, float weight, int minBand, int maxBand) {
        if (biome == null) return;
        BiomeRegistry.register(
            new BiomeDescriptor(biome, "minecraft").roles(BiomeRole.COAST)
                .temperatureBands(minBand, maxBand)
                .weight(weight)
                .worldTypes(DEFAULT_WORLD_TYPE));
    }

    private static BiomeDescriptor land(BiomeGenBase biome, float weight, int minBand, int maxBand) {
        if (biome == null) return null;
        BiomeDescriptor descriptor = new BiomeDescriptor(biome, "minecraft").roles(BiomeRole.LAND)
            .temperatureBands(minBand, maxBand)
            .weight(weight)
            .worldTypes(DEFAULT_WORLD_TYPE);
        BiomeRegistry.register(descriptor);
        return descriptor;
    }

    private static void humidityLand(BiomeGenBase biome, float weight, int minBand, int maxBand, float minHumidity,
        float maxHumidity) {
        if (biome == null) return;
        BiomeRegistry.register(
            new BiomeDescriptor(biome, "minecraft").roles(BiomeRole.LAND)
                .temperatureBands(minBand, maxBand)
                .humidity(minHumidity, maxHumidity)
                .weight(weight)
                .worldTypes(DEFAULT_WORLD_TYPE));
    }
}
