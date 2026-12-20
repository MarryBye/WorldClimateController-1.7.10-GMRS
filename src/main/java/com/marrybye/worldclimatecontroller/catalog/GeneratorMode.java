package com.marrybye.worldclimatecontroller.catalog;

/** Per-world WCC operating mode. Determined once at world creation and saved in world data. */
public enum GeneratorMode {

    /** WCC wraps only the base biome selection step for supported vanilla-style generators. */
    WRAP,
    /** A compatible generator explicitly calls the WCC API for climate and selects its own biomes. */
    NATIVE,
    /** WCC does not touch biome generation at all; only its read-only API remains available. */
    PASSIVE;

    public static GeneratorMode parse(String value, GeneratorMode fallback) {
        if (value == null) {
            return fallback;
        }
        String normalized = value.trim()
            .toUpperCase(java.util.Locale.ROOT);
        for (GeneratorMode mode : values()) {
            if (mode.name()
                .equals(normalized)) {
                return mode;
            }
        }
        return fallback;
    }
}
