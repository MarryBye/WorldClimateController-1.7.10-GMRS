package com.marrybye.worldclimatecontroller.compat;

import java.lang.reflect.Field;

import net.minecraft.world.biome.BiomeGenBase;

import com.marrybye.worldclimatecontroller.api.BiomeDescriptor;
import com.marrybye.worldclimatecontroller.api.BiomeRegistry;
import com.marrybye.worldclimatecontroller.api.BiomeRole;
import com.marrybye.worldclimatecontroller.common.VanillaBiomeDescriptors;

/** Built-in descriptors for Thaumcraft 4's overworld biomes (Magical Forest and Tainted Land). */
final class ThaumcraftDescriptors {

    private static final String MOD_ID = "Thaumcraft";

    private ThaumcraftDescriptors() {}

    static int registerAll() {
        Class<?> generatorClass = resolveClass("thaumcraft.common.lib.world.ThaumcraftWorldGenerator");
        BiomeGenBase magicalForest = biomeField(generatorClass, "biomeMagicalForest");
        BiomeGenBase taint = biomeField(generatorClass, "biomeTaint");
        if (magicalForest == null || taint == null) {
            for (BiomeGenBase biome : BiomeGenBase.getBiomeGenArray()) {
                if (biome == null || biome.biomeName == null) {
                    continue;
                }
                if (magicalForest == null && "Magical Forest".equals(biome.biomeName)) {
                    magicalForest = biome;
                } else if (taint == null && "Tainted Land".equals(biome.biomeName)) {
                    taint = biome;
                }
            }
        }

        int count = 0;
        // Thaumcraft registers Magical Forest in both COOL and WARM Forge groups and Tainted Land in both as well.
        // Keep them inside the temperate/cool/warm climate range, with Magical Forest preferring humid land.
        if (magicalForest != null) {
            BiomeRegistry.register(
                new BiomeDescriptor(magicalForest, MOD_ID).roles(BiomeRole.LAND)
                    .temperatureBands(1, 3)
                    .humidity(-0.35F, 1.0F)
                    .weight(0.55F)
                    .placementScale(0.85F)
                    .worldTypes(VanillaBiomeDescriptors.DEFAULT_WORLD_TYPE));
            count++;
        }
        if (taint != null) {
            BiomeRegistry.register(
                new BiomeDescriptor(taint, MOD_ID).roles(BiomeRole.LAND)
                    .temperatureBands(1, 3)
                    .humidity(-1.0F, 1.0F)
                    .weight(0.45F)
                    .placementScale(0.75F)
                    .worldTypes(VanillaBiomeDescriptors.DEFAULT_WORLD_TYPE));
            count++;
        }
        return count;
    }

    private static Class<?> resolveClass(String name) {
        try {
            return Class.forName(name);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static BiomeGenBase biomeField(Class<?> owner, String name) {
        if (owner == null) {
            return null;
        }
        try {
            Field field = owner.getDeclaredField(name);
            field.setAccessible(true);
            Object value = field.get(null);
            return value instanceof BiomeGenBase ? (BiomeGenBase) value : null;
        } catch (Throwable ignored) {
            return null;
        }
    }
}
