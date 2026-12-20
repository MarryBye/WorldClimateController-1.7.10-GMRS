package com.marrybye.worldclimatecontroller.catalog;

/** Placement role of a biome. A descriptor may declare several roles. */
public enum BiomeRole {

    LAND,
    COAST,
    RIVER,
    OCEAN,
    DEEP_OCEAN;

    public boolean isWater() {
        return this == COAST || this == RIVER || this == OCEAN || this == DEEP_OCEAN;
    }

    public boolean isOcean() {
        return this == OCEAN || this == DEEP_OCEAN;
    }

    public boolean isLandOnly() {
        return this == LAND;
    }

    public static BiomeRole parse(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.trim()
            .toUpperCase(java.util.Locale.ROOT)
            .replace('-', '_')
            .replace(' ', '_');
        if ("SHORE".equals(normalized) || "BEACH".equals(normalized)) {
            return COAST;
        }
        if ("DEEPOCEAN".equals(normalized) || "DEEP_OCEAN".equals(normalized)) {
            return DEEP_OCEAN;
        }
        for (BiomeRole role : values()) {
            if (role.name()
                .equals(normalized)) {
                return role;
            }
        }
        return null;
    }
}
