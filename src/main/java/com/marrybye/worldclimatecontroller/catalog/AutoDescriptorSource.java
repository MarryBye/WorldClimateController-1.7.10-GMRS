package com.marrybye.worldclimatecontroller.catalog;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;

import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.biome.BiomeGenMutated;
import net.minecraftforge.common.BiomeDictionary;
import net.minecraftforge.common.BiomeManager;
import net.minecraftforge.common.BiomeManager.BiomeEntry;
import net.minecraftforge.common.BiomeManager.BiomeType;

import com.marrybye.worldclimatecontroller.core.ClimateBands;

/**
 * Best-effort auto descriptors derived from the actual Forge biome registry.
 *
 * <p>
 * Inputs are {@link BiomeDictionary} tags, {@code biome.temperature}/{@code rainfall}, biome
 * {@code rootHeight}/{@code heightVariation} (terrain class), BiomeManager climate lists and
 * {@code BiomeEntry.itemWeight}. Biomes with only property-derived data get {@link Confidence#LOW}, wider climate
 * envelopes and smaller weight so they blend in without dominating well-described biomes. Non-overworld biomes are
 * skipped here and counted in catalog statistics.
 */
public final class AutoDescriptorSource implements DescriptorSource {

    public static final String OWNER = "auto";

    @Override
    public String getName() {
        return "auto";
    }

    @Override
    public DescriptorProvenance getProvenance() {
        return DescriptorProvenance.AUTO;
    }

    @Override
    public List<BiomeDescriptor> collect() {
        return collect(null);
    }

    public List<BiomeDescriptor> collect(CatalogStats.Builder stats) {
        IdentityHashMap<BiomeGenBase, Integer> weights = new IdentityHashMap<BiomeGenBase, Integer>();
        IdentityHashMap<BiomeGenBase, int[]> bands = new IdentityHashMap<BiomeGenBase, int[]>();
        boolean[] unknownType = new boolean[1];

        try {
            BiomeType[] types = BiomeManager.BiomeType.values();
            for (BiomeType type : types) {
                List<BiomeEntry> entries;
                try {
                    entries = BiomeManager.getBiomes(type);
                } catch (Throwable ignored) {
                    entries = null;
                }
                if (entries == null) {
                    continue;
                }
                for (BiomeEntry entry : entries) {
                    if (entry == null || entry.biome == null) {
                        continue;
                    }
                    int itemWeight = Math.max(1, entry.itemWeight);
                    Integer oldWeight = weights.get(entry.biome);
                    if (oldWeight == null || itemWeight > oldWeight.intValue()) {
                        weights.put(entry.biome, Integer.valueOf(itemWeight));
                    }
                    int minBand = 0;
                    int maxBand = 4;
                    if (type == BiomeType.ICY) {
                        minBand = 0;
                        maxBand = 1;
                    } else if (type == BiomeType.COOL) {
                        minBand = 1;
                        maxBand = 2;
                    } else if (type == BiomeType.WARM) {
                        minBand = 2;
                        maxBand = 3;
                    } else if (type == BiomeType.DESERT) {
                        minBand = 3;
                        maxBand = 4;
                    } else {
                        unknownType[0] = true;
                    }
                    mergeBands(bands, entry.biome, minBand, maxBand);
                }
            }
        } catch (Throwable ignored) {}

        IdentityHashMap<BiomeGenBase, Boolean> oceanBiomes = new IdentityHashMap<BiomeGenBase, Boolean>();
        try {
            for (BiomeGenBase biome : BiomeManager.oceanBiomes) {
                if (biome != null) {
                    oceanBiomes.put(biome, Boolean.TRUE);
                }
            }
        } catch (Throwable ignored) {}

        List<BiomeDescriptor> result = new ArrayList<BiomeDescriptor>();
        BiomeGenBase[] array = BiomeGenBase.getBiomeGenArray();
        if (array == null) {
            return result;
        }
        for (BiomeGenBase biome : array) {
            if (biome == null) {
                continue;
            }
            if (stats != null) {
                stats.registeredBiomes++;
            }
            if (isNonOverworld(biome)) {
                if (stats != null) {
                    stats.nonOverworld++;
                }
                continue;
            }
            BiomeDescriptor descriptor = describe(biome, weights, bands, oceanBiomes, unknownType[0], stats);
            if (descriptor != null) {
                result.add(descriptor);
            }
        }
        return result;
    }

    private static BiomeDescriptor describe(BiomeGenBase biome, IdentityHashMap<BiomeGenBase, Integer> weights,
        IdentityHashMap<BiomeGenBase, int[]> bands, IdentityHashMap<BiomeGenBase, Boolean> oceanBiomes,
        boolean unknownManagerType, CatalogStats.Builder stats) {
        if (biome instanceof BiomeGenMutated || biome.biomeID >= 128) {
            // Vanilla mutation variants are produced by GenLayerHills/RareBiome after base selection. Give them a
            // valid descriptor so they are never "unknown", but practically zero selection weight.
            BiomeGenBase base = biome.biomeID >= 128 ? BiomeGenBase.getBiome(biome.biomeID - 128) : null;
            BiomeDescriptor parent = describeBase(
                base != null ? base : biome,
                weights,
                bands,
                oceanBiomes,
                unknownManagerType);
            BiomeDescriptor.Builder builder = BiomeDescriptor.builder(biome, OWNER)
                .key(BiomeDescriptor.canonicalKey(OWNER, biome))
                .roles(
                    parent.getRoles()
                        .toArray(new BiomeRole[0]))
                .temperatureBands(parent.getMinTemperatureBand(), parent.getMaxTemperatureBand())
                .temperatureRange(parent.getMinTemperature(), parent.getMaxTemperature())
                .humidity(parent.getMinHumidity(), parent.getMaxHumidity())
                .terrainClass(parent.getTerrainClass())
                .worldTypes(
                    parent.getWorldTypes()
                        .toArray(new String[0]))
                .weight(0.03D)
                .placementScale(0.75D)
                .rare(true)
                .provenance(DescriptorProvenance.AUTO)
                .confidence(Confidence.LOW);
            return builder.build();
        }
        return describeBase(biome, weights, bands, oceanBiomes, unknownManagerType);
    }

    private static BiomeDescriptor describeBase(BiomeGenBase biome, IdentityHashMap<BiomeGenBase, Integer> weights,
        IdentityHashMap<BiomeGenBase, int[]> bands, IdentityHashMap<BiomeGenBase, Boolean> oceanBiomes,
        boolean unknownManagerType) {
        boolean hasManager = weights.containsKey(biome) && bands.containsKey(biome);
        boolean hasDictionary = false;
        boolean dictOcean = false;
        boolean dictRiver = false;
        boolean dictBeach = false;
        boolean dictCold = false;
        boolean dictHot = false;
        boolean dictWet = false;
        boolean dictDry = false;
        try {
            hasDictionary = BiomeDictionary.isBiomeRegistered(biome);
            if (hasDictionary) {
                dictOcean = BiomeDictionary.isBiomeOfType(biome, BiomeDictionary.Type.OCEAN);
                dictRiver = BiomeDictionary.isBiomeOfType(biome, BiomeDictionary.Type.RIVER);
                dictBeach = BiomeDictionary.isBiomeOfType(biome, BiomeDictionary.Type.BEACH);
                dictCold = BiomeDictionary.isBiomeOfType(biome, BiomeDictionary.Type.SNOWY)
                    || BiomeDictionary.isBiomeOfType(biome, BiomeDictionary.Type.COLD);
                dictHot = BiomeDictionary.isBiomeOfType(biome, BiomeDictionary.Type.HOT)
                    || BiomeDictionary.isBiomeOfType(biome, BiomeDictionary.Type.DRY)
                    || BiomeDictionary.isBiomeOfType(biome, BiomeDictionary.Type.SANDY)
                    || BiomeDictionary.isBiomeOfType(biome, BiomeDictionary.Type.MESA)
                    || BiomeDictionary.isBiomeOfType(biome, BiomeDictionary.Type.SAVANNA);
                dictWet = BiomeDictionary.isBiomeOfType(biome, BiomeDictionary.Type.WET)
                    || BiomeDictionary.isBiomeOfType(biome, BiomeDictionary.Type.JUNGLE)
                    || BiomeDictionary.isBiomeOfType(biome, BiomeDictionary.Type.SWAMP);
                dictDry = BiomeDictionary.isBiomeOfType(biome, BiomeDictionary.Type.DRY)
                    || BiomeDictionary.isBiomeOfType(biome, BiomeDictionary.Type.SANDY)
                    || BiomeDictionary.isBiomeOfType(biome, BiomeDictionary.Type.MESA);
            }
        } catch (Throwable ignored) {}

        BiomeRole role = BiomeRole.LAND;
        boolean isOceanBiome = oceanBiomes.containsKey(biome) || dictOcean
            || biome == BiomeGenBase.ocean
            || biome == BiomeGenBase.deepOcean
            || biome == BiomeGenBase.frozenOcean;
        if (isOceanBiome) {
            role = (biome == BiomeGenBase.deepOcean || biome == BiomeGenBase.frozenOcean || biome.rootHeight <= -1.2F)
                ? BiomeRole.DEEP_OCEAN
                : BiomeRole.OCEAN;
        } else if (biome == BiomeGenBase.river || biome == BiomeGenBase.frozenRiver || dictRiver) {
            role = BiomeRole.RIVER;
        } else if (biome == BiomeGenBase.beach || biome == BiomeGenBase.coldBeach
            || biome == BiomeGenBase.stoneBeach
            || biome == BiomeGenBase.mushroomIslandShore
            || dictBeach) {
                role = BiomeRole.COAST;
            }

        int minBand;
        int maxBand;
        if (hasManager) {
            int[] range = bands.get(biome);
            minBand = range[0];
            maxBand = range[1];
        } else {
            int band = ClimateBands.temperatureBand(vanillaToWccTemperature(biome.temperature));
            minBand = band;
            maxBand = band;
        }

        // Dictionary tags adjust the BiomeManager range when the manager list is missing or incomplete.
        if (hasManager) {
            if (dictCold && maxBand > 1 && biome.temperature <= 0.25F) {
                maxBand = Math.min(maxBand, 1);
            }
            if (dictHot && minBand < 3 && biome.temperature >= 1.0F) {
                minBand = Math.max(minBand, 3);
            }
        }

        double rawHumidity = clamp(vanillaToWccHumidity(biome.rainfall), -1.0D, 1.0D);
        double humidityMin = clamp(rawHumidity - 0.45D, -1.0D, 1.0D);
        double humidityMax = clamp(rawHumidity + 0.45D, -1.0D, 1.0D);
        if (dictWet) {
            humidityMin = Math.min(humidityMin, -0.1D);
            humidityMax = 1.0D;
        }
        if (dictDry) {
            humidityMin = -1.0D;
            humidityMax = Math.max(humidityMax, 0.15D);
        }

        Confidence confidence;
        if (hasManager && hasDictionary && !unknownManagerType) {
            confidence = Confidence.MEDIUM;
        } else if (hasManager) {
            confidence = unknownManagerType ? Confidence.LOW : Confidence.MEDIUM;
            if (unknownManagerType) {
                minBand = 0;
                maxBand = 4;
            }
        } else {
            confidence = hasDictionary ? Confidence.LOW : Confidence.LOW;
        }

        double weight = hasManager ? clamp(
            weights.get(biome)
                .intValue() / 10.0D,
            0.1D,
            2.0D) : 1.0D;
        if (biome == BiomeGenBase.mushroomIsland) {
            weight *= 0.08D;
        }
        double placementScale = confidence == Confidence.LOW ? 0.8D : 1.0D;
        boolean rare = (hasManager && weights.get(biome)
            .intValue() <= 2) || biome == BiomeGenBase.mushroomIsland;

        BiomeDescriptor.Builder builder = BiomeDescriptor.builder(biome, OWNER)
            .key(BiomeDescriptor.canonicalKey(OWNER, biome))
            .roles(role)
            .temperatureBands(minBand, maxBand)
            .humidity(humidityMin, humidityMax)
            .weight(weight)
            .placementScale(placementScale)
            .rare(rare)
            .provenance(DescriptorProvenance.AUTO);
        builder.widenForConfidence(confidence);
        return builder.build();
    }

    /** Linear mapping from vanilla biome temperature [~0, 2] to WCC temperature [-1, 1] matching snow threshold. */
    public static double vanillaToWccTemperature(double vanillaTemperature) {
        return clamp(vanillaTemperature * 0.7027027027027027D - 0.40540540540540543D, -1.0D, 1.0D);
    }

    public static double vanillaToWccHumidity(double rainfall) {
        return clamp(rainfall * 2.0D - 1.0D, -1.0D, 1.0D);
    }

    private static void mergeBands(IdentityHashMap<BiomeGenBase, int[]> bands, BiomeGenBase biome, int min, int max) {
        int[] existing = bands.get(biome);
        if (existing == null) {
            bands.put(biome, new int[] { min, max });
        } else {
            existing[0] = Math.min(existing[0], min);
            existing[1] = Math.max(existing[1], max);
        }
    }

    public static boolean isNonOverworld(BiomeGenBase biome) {
        if (biome == null || biome == BiomeGenBase.hell || biome == BiomeGenBase.sky) {
            return true;
        }
        try {
            if (BiomeDictionary.isBiomeRegistered(biome)
                && (BiomeDictionary.isBiomeOfType(biome, BiomeDictionary.Type.NETHER)
                    || BiomeDictionary.isBiomeOfType(biome, BiomeDictionary.Type.END))) {
                return true;
            }
        } catch (Throwable ignored) {}
        if (biome.biomeName != null) {
            String name = biome.biomeName.toLowerCase(Locale.ROOT);
            return name.contains("nether") || name.contains("hell")
                || name.contains("velmorra")
                || name.equals("sky")
                || name.equals("the end");
        }
        return false;
    }

    private static double clamp(double value, double min, double max) {
        return value < min ? min : (value > max ? max : value);
    }
}
