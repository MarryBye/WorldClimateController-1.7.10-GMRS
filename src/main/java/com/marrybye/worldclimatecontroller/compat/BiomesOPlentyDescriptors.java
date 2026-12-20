package com.marrybye.worldclimatecontroller.compat;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.world.biome.BiomeGenBase;

import com.marrybye.worldclimatecontroller.catalog.BiomeDescriptor;
import com.marrybye.worldclimatecontroller.catalog.BiomeRole;
import com.marrybye.worldclimatecontroller.catalog.Confidence;
import com.marrybye.worldclimatecontroller.catalog.DescriptorProvenance;

/**
 * Built-in BRIDGE descriptors for Biomes O' Plenty 1.7.10 overworld biomes. BOP does not add biomes through Forge's
 * BiomeManager, so descriptors are keyed by BOPCBiomes field names read via reflection; no BOP classes are referenced
 * directly and the bridge is only entered when {@code Loader.isModLoaded("BiomesOPlenty")} is true.
 */
final class BiomesOPlentyDescriptors {

    private static final String MOD_ID = "BiomesOPlenty";
    private static final double HUMIDITY_MIN = -1.0D;
    private static final double HUMIDITY_MAX = 1.0D;
    private static final double COLD_SNOWY_MAX = -0.32D;

    private enum Climate {

        SNOW(0, 1, -2.0D, COLD_SNOWY_MAX, HUMIDITY_MIN, HUMIDITY_MAX),
        COLD(1, 1, COLD_SNOWY_MAX, 2.0D, HUMIDITY_MIN, HUMIDITY_MAX),
        TEMPERATE(2, 2, -2.0D, 2.0D, HUMIDITY_MIN, HUMIDITY_MAX),
        WARM_DRY(3, 3, -2.0D, 2.0D, HUMIDITY_MIN, 0.10D),
        WET(3, 3, -2.0D, 2.0D, 0.10D, HUMIDITY_MAX),
        HOT(4, 4, -2.0D, 2.0D, HUMIDITY_MIN, 0.30D),
        HOT_HUMID(4, 4, -2.0D, 2.0D, 0.30D, HUMIDITY_MAX);

        final int minBand;
        final int maxBand;
        final double minTemperature;
        final double maxTemperature;
        final double minHumidity;
        final double maxHumidity;

        Climate(int minBand, int maxBand, double minTemperature, double maxTemperature, double minHumidity,
            double maxHumidity) {
            this.minBand = minBand;
            this.maxBand = maxBand;
            this.minTemperature = minTemperature;
            this.maxTemperature = maxTemperature;
            this.minHumidity = minHumidity;
            this.maxHumidity = maxHumidity;
        }
    }

    private static final class Entry {

        final String field;
        final int weight;

        Entry(String field, int weight) {
            this.field = field;
            this.weight = weight;
        }
    }

    private static final Entry[] SNOW = { new Entry("alps", 5), new Entry("arctic", 10),
        new Entry("snowyConiferousForest", 10), new Entry("frostForest", 7), new Entry("tundra", 7),
        new Entry("alpsForest", 5), new Entry("glacier", 5) };
    private static final Entry[] COLD = { new Entry("borealForest", 10), new Entry("coniferousForest", 10),
        new Entry("deadForest", 5), new Entry("fen", 10), new Entry("mapleWoods", 10), new Entry("shield", 7),
        new Entry("spruceWoods", 5) };
    private static final Entry[] TEMPERATE = { new Entry("bog", 7), new Entry("cherryBlossomGrove", 3),
        new Entry("deadSwamp", 5), new Entry("garden", 3), new Entry("grassland", 10), new Entry("grove", 7),
        new Entry("highland", 7), new Entry("landOfLakes", 5), new Entry("landOfLakesMarsh", 5), new Entry("marsh", 7),
        new Entry("meadow", 10), new Entry("meadowForest", 5), new Entry("moor", 7), new Entry("mysticGrove", 2),
        new Entry("ominousWoods", 2), new Entry("orchard", 3), new Entry("sacredSprings", 3),
        new Entry("seasonalForest", 10), new Entry("seasonalForestClearing", 5), new Entry("silkglades", 5),
        new Entry("shrubland", 10), new Entry("temperateRainforest", 10), new Entry("thicket", 5),
        new Entry("woodland", 10) };
    private static final Entry[] WARM_DRY = { new Entry("chaparral", 10), new Entry("crag", 3),
        new Entry("heathland", 10), new Entry("mountain", 10), new Entry("prairie", 10), new Entry("steppe", 5) };
    private static final Entry[] WET = { new Entry("bayou", 10), new Entry("deciduousForest", 10),
        new Entry("denseForest", 7), new Entry("flowerField", 3), new Entry("fungiForest", 3),
        new Entry("jadeCliffs", 3), new Entry("lavenderFields", 3), new Entry("lushSwamp", 10),
        new Entry("mangrove", 5), new Entry("originValley", 1), new Entry("quagmire", 5), new Entry("rainforest", 7),
        new Entry("redwoodForest", 5), new Entry("sludgepit", 5), new Entry("wetland", 7) };
    private static final Entry[] HOT = { new Entry("brushland", 10), new Entry("canyon", 5), new Entry("lushDesert", 5),
        new Entry("outback", 7), new Entry("volcano", 5), new Entry("wasteland", 3), new Entry("xericShrubland", 5),
        new Entry("canyonRavine", 5), new Entry("scrubland", 5) };
    private static final Entry[] HOT_HUMID = { new Entry("bambooForest", 5), new Entry("eucalyptusForest", 7),
        new Entry("tropicalRainforest", 5), new Entry("tropics", 5), new Entry("oasis", 5) };
    private static final Entry[] OCEAN = { new Entry("coralReef", 5), new Entry("kelpForest", 5) };
    private static final Entry[] RIVER = { new Entry("lushRiver", 4), new Entry("dryRiver", 4) };

    private BiomesOPlentyDescriptors() {}

    static List<BiomeDescriptor> build() {
        List<BiomeDescriptor> result = new ArrayList<BiomeDescriptor>();
        Class<?> contentClass;
        try {
            contentClass = Class.forName("biomesoplenty.api.content.BOPCBiomes");
        } catch (Throwable ignored) {
            return result;
        }
        Map<String, Field> fields = collectFields(contentClass);
        if (fields.isEmpty()) {
            return result;
        }
        registerLand(result, fields, SNOW, Climate.SNOW);
        registerLand(result, fields, COLD, Climate.COLD);
        registerLand(result, fields, TEMPERATE, Climate.TEMPERATE);
        registerLand(result, fields, WARM_DRY, Climate.WARM_DRY);
        registerLand(result, fields, WET, Climate.WET);
        registerLand(result, fields, HOT, Climate.HOT);
        registerLand(result, fields, HOT_HUMID, Climate.HOT_HUMID);
        registerOcean(result, fields, OCEAN);
        registerRiver(result, fields, RIVER);
        return result;
    }

    private static Map<String, Field> collectFields(Class<?> contentClass) {
        Map<String, Field> fields = new HashMap<String, Field>();
        try {
            for (Field field : contentClass.getFields()) {
                if (BiomeGenBase.class.isAssignableFrom(field.getType())) {
                    field.setAccessible(true);
                    fields.put(field.getName(), field);
                }
            }
        } catch (Throwable ignored) {}
        return fields;
    }

    private static void registerLand(List<BiomeDescriptor> result, Map<String, Field> fields, Entry[] entries,
        Climate climate) {
        for (Entry entry : entries) {
            BiomeGenBase biome = biome(fields, entry.field);
            if (biome == null || !isEnabled(biome)) {
                continue;
            }
            result.add(
                BiomeDescriptor.builder(biome, MOD_ID)
                    .key(BiomeDescriptor.canonicalKey(MOD_ID, biome))
                    .roles(BiomeRole.LAND)
                    .temperatureBands(climate.minBand, climate.maxBand)
                    .temperatureRange(climate.minTemperature, climate.maxTemperature)
                    .humidity(climate.minHumidity, climate.maxHumidity)
                    .weight(descriptorWeight(entry.weight))
                    .placementScale(placementScale(entry.weight))
                    .provenance(DescriptorProvenance.BRIDGE)
                    .confidence(Confidence.HIGH)
                    .build());
        }
    }

    private static void registerOcean(List<BiomeDescriptor> result, Map<String, Field> fields, Entry[] entries) {
        for (Entry entry : entries) {
            BiomeGenBase biome = biome(fields, entry.field);
            if (biome == null || !isEnabled(biome)) {
                continue;
            }
            BiomeRole role = "kelpForest".equals(entry.field) ? BiomeRole.DEEP_OCEAN : BiomeRole.OCEAN;
            result.add(
                BiomeDescriptor.builder(biome, MOD_ID)
                    .key(BiomeDescriptor.canonicalKey(MOD_ID, biome))
                    .roles(role)
                    .temperatureBands(1, 3)
                    .humidity(HUMIDITY_MIN, HUMIDITY_MAX)
                    .weight(descriptorWeight(entry.weight))
                    .placementScale(placementScale(entry.weight))
                    .provenance(DescriptorProvenance.BRIDGE)
                    .confidence(Confidence.HIGH)
                    .build());
        }
    }

    private static void registerRiver(List<BiomeDescriptor> result, Map<String, Field> fields, Entry[] entries) {
        for (Entry entry : entries) {
            BiomeGenBase biome = biome(fields, entry.field);
            if (biome == null || !isEnabled(biome)) {
                continue;
            }
            BiomeDescriptor.Builder builder = BiomeDescriptor.builder(biome, MOD_ID)
                .key(BiomeDescriptor.canonicalKey(MOD_ID, biome))
                .roles(BiomeRole.RIVER)
                .humidity(HUMIDITY_MIN, HUMIDITY_MAX)
                .weight(descriptorWeight(entry.weight))
                .placementScale(placementScale(entry.weight))
                .provenance(DescriptorProvenance.BRIDGE)
                .confidence(Confidence.HIGH);
            if ("dryRiver".equals(entry.field)) {
                builder.temperatureBands(2, 4)
                    .humidity(HUMIDITY_MIN, 0.10D);
            } else {
                builder.temperatureBands(1, 3);
            }
            result.add(builder.build());
        }
    }

    private static BiomeGenBase biome(Map<String, Field> fields, String name) {
        Field field = fields.get(name);
        if (field == null) {
            return null;
        }
        try {
            Object value = field.get(null);
            return value instanceof BiomeGenBase ? (BiomeGenBase) value : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static double descriptorWeight(int bopWeight) {
        int clamped = Math.max(1, Math.min(10, bopWeight));
        return 0.10D + clamped * 0.055D;
    }

    private static double placementScale(int bopWeight) {
        if (bopWeight <= 3) {
            return 0.65D;
        }
        if (bopWeight <= 5) {
            return 0.8D;
        }
        return 1.0D;
    }

    private static boolean isEnabled(BiomeGenBase biome) {
        try {
            return checkEnabled(biome);
        } catch (Throwable ignored) {
            return true;
        }
    }

    private static boolean checkEnabled(BiomeGenBase biome) throws Exception {
        Class<?> manager = Class.forName("biomesoplenty.common.world.BOPBiomeManager");
        Field overworldBiomes = manager.getField("overworldBiomes");
        Field overworldSubBiomes = manager.getField("overworldSubBiomes");
        Field overworldRiverBiomes = manager.getField("overworldRiverBiomes");
        Object mainLists = overworldBiomes.get(null);
        Object subLists = overworldSubBiomes.get(null);
        Object riverArray = overworldRiverBiomes.get(null);
        if (mainLists == null || subLists == null || riverArray == null) {
            return true;
        }
        Field entryBiome = Class.forName("net.minecraftforge.common.BiomeManager$BiomeEntry")
            .getDeclaredField("biome");
        entryBiome.setAccessible(true);
        if (containsInLists(mainLists, entryBiome, biome) || containsInLists(subLists, entryBiome, biome)) {
            return true;
        }
        int length = Array.getLength(riverArray);
        for (int i = 0; i < length; i++) {
            Object value = Array.get(riverArray, i);
            if (value == biome && i != biome.biomeID) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsInLists(Object lists, Field entryBiome, BiomeGenBase biome) throws Exception {
        int length = Array.getLength(lists);
        for (int i = 0; i < length; i++) {
            Object list = Array.get(lists, i);
            if (!(list instanceof Iterable)) {
                continue;
            }
            for (Object entry : (Iterable<?>) list) {
                if (entry != null && entryBiome.get(entry) == biome) {
                    return true;
                }
            }
        }
        return false;
    }
}
