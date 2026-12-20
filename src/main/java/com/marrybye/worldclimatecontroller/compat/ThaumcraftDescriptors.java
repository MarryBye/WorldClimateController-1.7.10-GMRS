package com.marrybye.worldclimatecontroller.compat;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.world.biome.BiomeGenBase;

import com.marrybye.worldclimatecontroller.catalog.BiomeDescriptor;
import com.marrybye.worldclimatecontroller.catalog.BiomeRole;
import com.marrybye.worldclimatecontroller.catalog.Confidence;
import com.marrybye.worldclimatecontroller.catalog.DescriptorProvenance;

/** Built-in BRIDGE descriptors for Thaumcraft 4's overworld biomes (Magical Forest and Tainted Land). */
final class ThaumcraftDescriptors {

    private static final String MOD_ID = "Thaumcraft";

    private ThaumcraftDescriptors() {}

    static List<BiomeDescriptor> build() {
        List<BiomeDescriptor> result = new ArrayList<BiomeDescriptor>();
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
        if (magicalForest != null) {
            result.add(
                BiomeDescriptor.builder(magicalForest, MOD_ID)
                    .key(BiomeDescriptor.canonicalKey(MOD_ID, magicalForest))
                    .roles(BiomeRole.LAND)
                    .temperatureBands(1, 3)
                    .humidity(-0.35D, 1.0D)
                    .weight(0.55D)
                    .placementScale(0.85D)
                    .provenance(DescriptorProvenance.BRIDGE)
                    .confidence(Confidence.HIGH)
                    .build());
        }
        if (taint != null) {
            result.add(
                BiomeDescriptor.builder(taint, MOD_ID)
                    .key(BiomeDescriptor.canonicalKey(MOD_ID, taint))
                    .roles(BiomeRole.LAND)
                    .temperatureBands(1, 3)
                    .humidity(-1.0D, 1.0D)
                    .weight(0.45D)
                    .placementScale(0.75D)
                    .provenance(DescriptorProvenance.BRIDGE)
                    .confidence(Confidence.HIGH)
                    .build());
        }
        return result;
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
