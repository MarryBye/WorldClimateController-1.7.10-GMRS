package com.marrybye.worldclimatecontroller.catalog;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.minecraft.world.biome.BiomeGenBase;

/**
 * Immutable, per-world catalog of enabled biome descriptors built lazily from the actual Forge biome registry,
 * explicit API/IMC declarations, built-in compat bridges, auto descriptors and JSON overrides.
 */
public final class BiomeCatalog {

    private final List<BiomeDescriptor> descriptors;
    private final IdentityHashMap<BiomeGenBase, BiomeDescriptor> byBiome;
    private final Map<String, BiomeDescriptor> byKey;
    private final CatalogStats stats;
    private final String hash;

    BiomeCatalog(List<BiomeDescriptor> descriptors, CatalogStats stats) {
        List<BiomeDescriptor> sorted = new ArrayList<BiomeDescriptor>(descriptors);
        Collections.sort(
            sorted,
            (left, right) -> left.getStableKey()
                .compareTo(right.getStableKey()));
        this.descriptors = Collections.unmodifiableList(sorted);
        IdentityHashMap<BiomeGenBase, BiomeDescriptor> biomeMap = new IdentityHashMap<BiomeGenBase, BiomeDescriptor>();
        Map<String, BiomeDescriptor> keyMap = new LinkedHashMap<String, BiomeDescriptor>();
        for (BiomeDescriptor descriptor : sorted) {
            biomeMap.put(descriptor.getBiome(), descriptor);
            keyMap.putIfAbsent(descriptor.getNormalizedKey(), descriptor);
        }
        this.byBiome = biomeMap;
        this.byKey = Collections.unmodifiableMap(keyMap);
        this.stats = stats;
        this.hash = computeHash(sorted);
    }

    /** Empty catalog used only as a crash-safe fallback when catalog construction fails unexpectedly. */
    public static BiomeCatalog empty() {
        return new BiomeCatalog(Collections.<BiomeDescriptor>emptyList(), new CatalogStats.Builder().build());
    }

    public List<BiomeDescriptor> getDescriptors() {
        return descriptors;
    }

    public CatalogStats getStats() {
        return stats;
    }

    public String getHash() {
        return hash;
    }

    public BiomeDescriptor getDescriptor(BiomeGenBase biome) {
        return biome == null ? null : byBiome.get(biome);
    }

    public boolean supports(BiomeGenBase biome) {
        return byBiome.containsKey(biome);
    }

    public List<BiomeDescriptor> descriptorsForRole(BiomeRole role, String worldTypeId) {
        List<BiomeDescriptor> result = new ArrayList<BiomeDescriptor>();
        for (BiomeDescriptor descriptor : descriptors) {
            if (descriptor.hasRole(role) && descriptor.availableFor(worldTypeId)) {
                result.add(descriptor);
            }
        }
        return result;
    }

    /** Finds an enabled descriptor by canonical key, {@code name:<biome name>} or numeric id. */
    public BiomeDescriptor find(String id) {
        return findBySpec(id, descriptors);
    }

    static BiomeDescriptor findBySpec(String id, List<BiomeDescriptor> descriptors) {
        if (id == null) {
            return null;
        }
        String raw = id.trim();
        if (raw.isEmpty()) {
            return null;
        }
        String normalized = raw.toLowerCase(Locale.ROOT);
        if (normalized.startsWith("name:")) {
            String name = raw.substring(5)
                .trim()
                .toLowerCase(Locale.ROOT);
            for (BiomeDescriptor descriptor : descriptors) {
                BiomeGenBase biome = descriptor.getBiome();
                if (biome != null && biome.biomeName != null
                    && biome.biomeName.toLowerCase(Locale.ROOT)
                        .equals(name)) {
                    return descriptor;
                }
            }
            return null;
        }
        int numericId = -1;
        if (normalized.startsWith("id:")) {
            numericId = parseIntSafe(normalized.substring(3));
        } else if (normalized.matches("-?\\d+")) {
            numericId = parseIntSafe(normalized);
        }
        if (numericId >= 0) {
            for (BiomeDescriptor descriptor : descriptors) {
                if (descriptor.getBiome() != null && descriptor.getBiome().biomeID == numericId) {
                    return descriptor;
                }
            }
            return null;
        }
        for (BiomeDescriptor descriptor : descriptors) {
            if (descriptor.getNormalizedKey()
                .equals(normalized)) {
                return descriptor;
            }
        }
        // Fallback: match the slug part against the descriptor key or the biome display name slug when unambiguous.
        // This keeps user JSON ids such as minecraft:plains working even if an explicit API descriptor uses a custom
        // key.
        String slugPart = normalized.contains(":") ? normalized.substring(normalized.indexOf(':') + 1) : normalized;
        BiomeDescriptor match = null;
        for (BiomeDescriptor descriptor : descriptors) {
            String key = descriptor.getNormalizedKey();
            String keySlug = key.contains(":") ? key.substring(key.indexOf(':') + 1) : key;
            BiomeGenBase biome = descriptor.getBiome();
            String biomeSlug = biome == null ? "" : slugify(biome.biomeName);
            if (!keySlug.equals(slugPart) && !biomeSlug.equals(slugPart)) {
                continue;
            }
            if (match != null) {
                return null; // ambiguous slug
            }
            match = descriptor;
        }
        return match;
    }

    private static String slugify(String name) {
        if (name == null) {
            return "";
        }
        StringBuilder slug = new StringBuilder(name.length());
        boolean lastUnderscore = false;
        for (int i = 0; i < name.length(); i++) {
            char c = Character.toLowerCase(name.charAt(i));
            if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')) {
                slug.append(c);
                lastUnderscore = false;
            } else if (!lastUnderscore && slug.length() > 0) {
                slug.append('_');
                lastUnderscore = true;
            }
        }
        while (slug.length() > 0 && slug.charAt(slug.length() - 1) == '_') {
            slug.setLength(slug.length() - 1);
        }
        return slug.toString();
    }

    private static int parseIntSafe(String value) {
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    private static String computeHash(List<BiomeDescriptor> descriptors) {
        long hash = 0xCBF29CE484222325L;
        for (BiomeDescriptor descriptor : descriptors) {
            String[] parts = { descriptor.getStableKey(), descriptor.getRoles()
                .toString(), String.valueOf(descriptor.getMinTemperatureBand()),
                String.valueOf(descriptor.getMaxTemperatureBand()), Double.toString(descriptor.getMinTemperature()),
                Double.toString(descriptor.getMaxTemperature()), Double.toString(descriptor.getMinHumidity()),
                Double.toString(descriptor.getMaxHumidity()), String.valueOf(descriptor.getTerrainClass()),
                Double.toString(descriptor.getWeight()), Double.toString(descriptor.getPlacementScale()),
                String.valueOf(descriptor.isRare()), descriptor.getWorldTypes()
                    .toString(),
                String.valueOf(descriptor.getPriority()), String.valueOf(descriptor.getProvenance()) };
            for (String part : parts) {
                for (int i = 0; i < part.length(); i++) {
                    hash ^= part.charAt(i);
                    hash *= 0x100000001B3L;
                }
                hash ^= '|';
                hash *= 0x100000001B3L;
            }
        }
        return Long.toHexString(hash);
    }
}
