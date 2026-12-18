package com.marrybye.worldclimatecontroller.common;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.world.biome.BiomeGenBase;
import net.minecraftforge.common.BiomeDictionary;
import net.minecraftforge.common.BiomeManager;
import net.minecraftforge.common.BiomeManager.BiomeEntry;
import net.minecraftforge.common.BiomeManager.BiomeType;

import com.marrybye.worldclimatecontroller.api.BiomeDescriptor;
import com.marrybye.worldclimatecontroller.api.BiomeRegistry;
import com.marrybye.worldclimatecontroller.api.BiomeRole;

/**
 * Best-effort auto descriptors for third-party overworld biomes added through Forge's BiomeManager lists. Explicit WCC
 * registrations always win; unknown biomes still work and get approximate climate bands instead of crashing or being
 * silently dropped.
 */
public final class AutoBiomeDescriptors {

    private AutoBiomeDescriptors() {}

    public static void registerMissing() {
        Set<BiomeGenBase> seen = new HashSet<BiomeGenBase>();
        for (BiomeType type : BiomeType.values()) {
            java.util.List<BiomeEntry> entries = BiomeManager.getBiomes(type);
            if (entries == null) {
                continue;
            }
            for (BiomeEntry entry : entries) {
                if (entry == null || entry.biome == null || !seen.add(entry.biome)) {
                    continue;
                }
                if (BiomeRegistry.contains(entry.biome)) {
                    continue;
                }
                if (isNonOverworld(entry.biome)) {
                    continue;
                }
                int minBand = 0;
                int maxBand = 4;
                switch (type) {
                    case ICY:
                        minBand = 0;
                        maxBand = 1;
                        break;
                    case COOL:
                        minBand = 1;
                        maxBand = 2;
                        break;
                    case WARM:
                        minBand = 2;
                        maxBand = 3;
                        break;
                    case DESERT:
                        minBand = 3;
                        maxBand = 4;
                        break;
                    default:
                        break;
                }
                float weight = Math.max(0.1F, Math.min(2.0F, entry.itemWeight / 10.0F));
                BiomeRole role = roleFor(entry.biome, BiomeRole.LAND);
                BiomeRegistry.register(
                    new BiomeDescriptor(entry.biome, "auto").roles(role)
                        .temperatureBands(minBand, maxBand)
                        .weight(weight));
            }
        }
        for (BiomeGenBase biome : BiomeManager.oceanBiomes) {
            if (biome == null || !seen.add(biome) || BiomeRegistry.contains(biome) || isNonOverworld(biome)) {
                continue;
            }
            int minBand = 0;
            int maxBand = 4;
            if (biome.temperature <= 0.15F) {
                minBand = 0;
                maxBand = 1;
            } else if (biome.temperature >= 0.8F) {
                minBand = 3;
                maxBand = 4;
            } else {
                minBand = 1;
                maxBand = 3;
            }
            BiomeRegistry.register(
                new BiomeDescriptor(biome, "auto").roles(BiomeRole.OCEAN, BiomeRole.DEEP_OCEAN)
                    .temperatureBands(minBand, maxBand)
                    .weight(0.5F));
        }
    }

    private static BiomeRole roleFor(BiomeGenBase biome, BiomeRole fallback) {
        if (biome == BiomeGenBase.hell || biome == BiomeGenBase.sky) {
            return fallback;
        }
        if (BiomeDictionary.isBiomeRegistered(biome)) {
            if (BiomeDictionary.isBiomeOfType(biome, BiomeDictionary.Type.OCEAN)) {
                return BiomeRole.OCEAN;
            }
            if (BiomeDictionary.isBiomeOfType(biome, BiomeDictionary.Type.RIVER)) {
                return BiomeRole.RIVER;
            }
            if (BiomeDictionary.isBiomeOfType(biome, BiomeDictionary.Type.BEACH)) {
                return BiomeRole.COAST;
            }
        }
        return fallback;
    }

    private static boolean isNonOverworld(BiomeGenBase biome) {
        if (biome == BiomeGenBase.hell || biome == BiomeGenBase.sky) {
            return true;
        }
        if (BiomeDictionary.isBiomeRegistered(biome)) {
            if (BiomeDictionary.isBiomeOfType(biome, BiomeDictionary.Type.NETHER)
                || BiomeDictionary.isBiomeOfType(biome, BiomeDictionary.Type.END)) {
                return true;
            }
        }
        if (biome.biomeName != null) {
            String name = biome.biomeName.toLowerCase(java.util.Locale.ROOT);
            return name.contains("nether") || name.contains("hell")
                || name.contains("velmorra")
                || name.equals("sky")
                || name.equals("the end");
        }
        return false;
    }
}
