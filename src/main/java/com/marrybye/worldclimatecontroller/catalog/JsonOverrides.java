package com.marrybye.worldclimatecontroller.catalog;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

/**
 * User/modpack JSON overrides from {@code config/worldclimatecontroller-biomes.json}. JSON entries have the highest
 * priority and may replace any field of an existing descriptor or disable a biome with {@code "enabled": false}.
 * Unknown fields are ignored with a warning and malformed files never crash the mod.
 */
public final class JsonOverrides {

    public static final String FILE_NAME = "worldclimatecontroller-biomes.json";
    public static final int FORMAT_VERSION = 1;

    private static final Set<String> ALLOWED_FIELDS = new HashSet<String>(
        Arrays.asList(
            "id",
            "name",
            "biomeId",
            "enabled",
            "roles",
            "temperatureBands",
            "temperatureRange",
            "humidity",
            "terrainClass",
            "weight",
            "placementScale",
            "rare",
            "worldTypes",
            "priority",
            "grassColor",
            "foliageColor",
            "waterColor"));

    private JsonOverrides() {}

    public static List<BiomeDescriptor> apply(List<BiomeDescriptor> baseDescriptors, File configDir,
        CatalogStats.Builder stats) {
        List<BiomeDescriptor> merged = new ArrayList<BiomeDescriptor>(baseDescriptors);
        if (configDir == null) {
            return merged;
        }
        File file = new File(configDir, FILE_NAME);
        if (!file.isFile()) {
            return merged;
        }
        JsonElement root;
        Reader reader = null;
        try {
            reader = new InputStreamReader(new FileInputStream(file), Charset.forName("UTF-8"));
            root = new JsonParser().parse(reader);
        } catch (Throwable throwable) {
            if (stats != null) {
                stats.warning(
                    "JSON override file " + file.getName()
                        + " could not be parsed and was ignored: "
                        + throwable.getClass()
                            .getSimpleName());
                stats.reject("json-parse-error");
            }
            return merged;
        } finally {
            if (reader != null) {
                try {
                    reader.close();
                } catch (Throwable ignored) {}
            }
        }
        if (root == null || !root.isJsonObject()) {
            if (stats != null) {
                stats.warning("JSON override root must be an object; file ignored");
                stats.reject("json-invalid-root");
            }
            return merged;
        }
        JsonObject object = root.getAsJsonObject();
        for (Map.Entry<String, JsonElement> fieldEntry : object.entrySet()) {
            String key = fieldEntry.getKey();
            if (!"biomes".equals(key) && !"formatVersion".equals(key)) {
                warn(stats, "Unknown top-level JSON override field '" + key + "' ignored");
            }
        }
        JsonElement biomesElement = object.get("biomes");
        if (biomesElement == null || !biomesElement.isJsonArray()) {
            warn(stats, "JSON override file has no 'biomes' array; file ignored");
            return merged;
        }
        JsonArray biomes = biomesElement.getAsJsonArray();
        for (JsonElement entryElement : biomes) {
            if (entryElement == null || !entryElement.isJsonObject()) {
                warn(stats, "JSON override entry is not an object; skipped");
                if (stats != null) stats.reject("json-invalid-entry");
                continue;
            }
            JsonObject entry = entryElement.getAsJsonObject();
            for (Map.Entry<String, JsonElement> fieldEntry : entry.entrySet()) {
                String field = fieldEntry.getKey();
                if (!ALLOWED_FIELDS.contains(field)) {
                    warn(stats, "Unknown JSON override field '" + field + "' ignored");
                }
            }
            String spec = readId(entry);
            if (spec == null) {
                warn(stats, "JSON override entry has no id/name/biomeId; skipped");
                if (stats != null) stats.reject("json-missing-id");
                continue;
            }
            int index = findDescriptorIndex(merged, spec, entry);
            if (index < 0) {
                warn(stats, "JSON override references unknown biome '" + spec + "'; skipped");
                if (stats != null) {
                    stats.jsonUnmatched++;
                    stats.reject("json-unmatched");
                }
                continue;
            }
            BiomeDescriptor existing = merged.get(index);
            BiomeDescriptor.Builder builder = existing.toBuilder()
                .provenance(DescriptorProvenance.JSON)
                .confidence(Confidence.HIGH)
                .enabled(true);
            applyFields(builder, entry, stats);
            merged.set(index, builder.build());
            if (stats != null) {
                stats.jsonApplied++;
            }
        }
        return merged;
    }

    private static String readId(JsonObject entry) {
        String id = readString(entry, "id");
        if (id != null && !id.trim()
            .isEmpty()) {
            return id.trim();
        }
        String name = readString(entry, "name");
        if (name != null && !name.trim()
            .isEmpty()) {
            return "name:" + name.trim();
        }
        JsonElement biomeId = entry.get("biomeId");
        if (biomeId != null && biomeId.isJsonPrimitive()) {
            try {
                return "id:" + biomeId.getAsInt();
            } catch (Throwable ignored) {}
        }
        return null;
    }

    private static int findDescriptorIndex(List<BiomeDescriptor> descriptors, String spec, JsonObject entry) {
        BiomeDescriptor match = BiomeCatalog.findBySpec(spec, descriptors);
        if (match == null && entry.has("name")) {
            String name = readString(entry, "name");
            if (name != null) {
                match = BiomeCatalog.findBySpec("name:" + name, descriptors);
            }
        }
        if (match == null) {
            return -1;
        }
        for (int i = 0; i < descriptors.size(); i++) {
            if (descriptors.get(i) == match) {
                return i;
            }
        }
        return -1;
    }

    private static void applyFields(BiomeDescriptor.Builder builder, JsonObject entry, CatalogStats.Builder stats) {
        if (entry.has("enabled")) {
            Boolean enabled = readBoolean(entry, "enabled", stats, "enabled");
            if (enabled != null) {
                builder.enabled(enabled.booleanValue());
            }
        }
        if (entry.has("roles")) {
            JsonArray array = readArray(entry, "roles", stats);
            if (array != null) {
                List<BiomeRole> roles = new ArrayList<BiomeRole>();
                for (JsonElement element : array) {
                    String name = asString(element);
                    BiomeRole role = BiomeRole.parse(name);
                    if (role == null) {
                        warn(stats, "Unknown biome role '" + name + "' ignored");
                    } else {
                        roles.add(role);
                    }
                }
                if (!roles.isEmpty()) {
                    builder.roles(roles.toArray(new BiomeRole[0]));
                }
            }
        }
        if (entry.has("temperatureBands")) {
            JsonArray array = readArray(entry, "temperatureBands", stats);
            if (array != null) {
                int[] bands = new int[array.size()];
                int count = 0;
                for (JsonElement element : array) {
                    if (element == null || !element.isJsonPrimitive()) {
                        continue;
                    }
                    JsonPrimitive primitive = element.getAsJsonPrimitive();
                    int band = -1;
                    if (primitive.isNumber()) {
                        int numeric = primitive.getAsInt();
                        if (numeric >= 0
                            && numeric < com.marrybye.worldclimatecontroller.core.ClimateBands.BAND_COUNT) {
                            band = numeric;
                        }
                    } else if (primitive.isString()) {
                        band = com.marrybye.worldclimatecontroller.core.ClimateBands
                            .bandFromName(primitive.getAsString());
                    }
                    if (band >= 0) {
                        bands[count++] = band;
                    } else {
                        warn(stats, "Unknown temperature band '" + element + "' ignored");
                    }
                }
                if (count > 0) {
                    builder.temperatureBands(Arrays.copyOf(bands, count));
                }
            }
        }
        if (entry.has("temperatureRange")) {
            double[] pair = readPair(entry, "temperatureRange", stats);
            if (pair != null) {
                builder.temperatureRange(pair[0], pair[1]);
            }
        }
        if (entry.has("humidity")) {
            double[] pair = readPair(entry, "humidity", stats);
            if (pair != null) {
                builder.humidity(pair[0], pair[1]);
            }
        }
        if (entry.has("terrainClass")) {
            String value = readString(entry, "terrainClass");
            TerrainClass terrainClass = TerrainClass.parse(value);
            if (terrainClass != null) {
                builder.terrainClass(terrainClass);
            } else {
                warn(stats, "Unknown terrainClass '" + value + "' ignored");
            }
        }
        if (entry.has("weight")) {
            Double value = readDouble(entry, "weight", stats);
            if (value != null) {
                builder.weight(value.doubleValue());
            }
        }
        if (entry.has("placementScale")) {
            Double value = readDouble(entry, "placementScale", stats);
            if (value != null) {
                builder.placementScale(value.doubleValue());
            }
        }
        if (entry.has("rare")) {
            Boolean value = readBoolean(entry, "rare", stats, "rare");
            if (value != null) {
                builder.rare(value.booleanValue());
            }
        }
        if (entry.has("worldTypes")) {
            JsonArray array = readArray(entry, "worldTypes", stats);
            if (array != null) {
                List<String> types = new ArrayList<String>();
                for (JsonElement element : array) {
                    String value = asString(element);
                    if (value != null && !value.trim()
                        .isEmpty()) {
                        types.add(value.trim());
                    }
                }
                builder.worldTypeList(types);
            }
        }
        if (entry.has("priority")) {
            JsonElement element = entry.get("priority");
            if (element != null && element.isJsonPrimitive()) {
                try {
                    builder.priority(element.getAsInt());
                } catch (Throwable ignored) {
                    warn(stats, "Invalid priority '" + element + "' ignored");
                }
            }
        }
        applyColor(builder, entry, "grassColor", 0, stats);
        applyColor(builder, entry, "foliageColor", 1, stats);
        applyColor(builder, entry, "waterColor", 2, stats);
    }

    private static void applyColor(BiomeDescriptor.Builder builder, JsonObject entry, String field, int channel,
        CatalogStats.Builder stats) {
        if (!entry.has(field)) {
            return;
        }
        JsonElement element = entry.get(field);
        if (element == null || !element.isJsonPrimitive()) {
            return;
        }
        int rgb = -1;
        try {
            JsonPrimitive primitive = element.getAsJsonPrimitive();
            if (primitive.isNumber()) {
                rgb = primitive.getAsInt();
            } else if (primitive.isString()) {
                String text = primitive.getAsString()
                    .trim();
                if (text.startsWith("#")) {
                    text = text.substring(1);
                } else if (text.startsWith("0x") || text.startsWith("0X")) {
                    text = text.substring(2);
                }
                rgb = (int) Long.parseLong(text, 16);
            }
        } catch (Throwable ignored) {
            warn(stats, "Invalid color for '" + field + "' ignored");
            return;
        }
        if (rgb < 0) {
            return;
        }
        if (channel == 0) {
            builder.grassColor(rgb);
        } else if (channel == 1) {
            builder.foliageColor(rgb);
        } else {
            builder.waterColor(rgb);
        }
    }

    private static JsonArray readArray(JsonObject entry, String field, CatalogStats.Builder stats) {
        JsonElement element = entry.get(field);
        if (element == null || !element.isJsonArray()) {
            warn(stats, "Field '" + field + "' must be an array; ignored");
            return null;
        }
        return element.getAsJsonArray();
    }

    private static double[] readPair(JsonObject entry, String field, CatalogStats.Builder stats) {
        JsonArray array = readArray(entry, field, stats);
        if (array == null || array.size() < 2) {
            warn(stats, "Field '" + field + "' must contain two numbers; ignored");
            return null;
        }
        try {
            double first = array.get(0)
                .getAsDouble();
            double second = array.get(1)
                .getAsDouble();
            if (Double.isNaN(first) || Double.isInfinite(first) || Double.isNaN(second) || Double.isInfinite(second)) {
                warn(stats, "Field '" + field + "' contains non-finite numbers; ignored");
                return null;
            }
            return new double[] { first, second };
        } catch (Throwable ignored) {
            warn(stats, "Field '" + field + "' must contain two numbers; ignored");
            return null;
        }
    }

    private static Double readDouble(JsonObject entry, String field, CatalogStats.Builder stats) {
        JsonElement element = entry.get(field);
        if (element == null || !element.isJsonPrimitive()) {
            warn(stats, "Field '" + field + "' must be a number; ignored");
            return null;
        }
        try {
            double value = element.getAsDouble();
            if (Double.isNaN(value) || Double.isInfinite(value)) {
                warn(stats, "Field '" + field + "' must be finite; ignored");
                return null;
            }
            return Double.valueOf(value);
        } catch (Throwable ignored) {
            warn(stats, "Field '" + field + "' must be a number; ignored");
            return null;
        }
    }

    private static Boolean readBoolean(JsonObject entry, String field, CatalogStats.Builder stats, String label) {
        JsonElement element = entry.get(field);
        if (element == null || !element.isJsonPrimitive()
            || !element.getAsJsonPrimitive()
                .isBoolean()) {
            warn(stats, "Field '" + label + "' must be a boolean; ignored");
            return null;
        }
        return Boolean.valueOf(element.getAsBoolean());
    }

    private static String readString(JsonObject entry, String field) {
        JsonElement element = entry.get(field);
        if (element == null || !element.isJsonPrimitive()) {
            return null;
        }
        try {
            return element.getAsString();
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String asString(JsonElement element) {
        if (element == null || !element.isJsonPrimitive()) {
            return null;
        }
        try {
            return element.getAsString();
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void warn(CatalogStats.Builder stats, String message) {
        if (stats != null) {
            stats.warning(message);
        }
    }
}
