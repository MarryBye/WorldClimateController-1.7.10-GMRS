package com.marrybye.worldclimatecontroller.catalog;

/** Limited set of terrain classes derived from biome rootHeight / heightVariation and placement role. */
public enum TerrainClass {

    DEEP_OCEAN,
    OCEAN,
    SHORE,
    PLAINS,
    HILLS,
    MOUNTAINS;

    public boolean isWaterClass() {
        return this == DEEP_OCEAN || this == OCEAN;
    }

    public boolean isLandClass() {
        return this == SHORE || this == PLAINS || this == HILLS || this == MOUNTAINS;
    }

    /** Transition cost between two classes; 0 means same class. Used for soft expansion and audit metrics. */
    public int transitionCost(TerrainClass other) {
        if (other == null || other == this) {
            return 0;
        }
        if (isWaterClass() != other.isWaterClass()) {
            return 10;
        }
        if (isWaterClass()) {
            return 1;
        }
        int distance = Math.abs(landRank(this) - landRank(other));
        return distance;
    }

    private static int landRank(TerrainClass value) {
        switch (value) {
            case SHORE:
                return 0;
            case PLAINS:
                return 1;
            case HILLS:
                return 2;
            case MOUNTAINS:
                return 3;
            default:
                return 1;
        }
    }

    public static TerrainClass parse(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.trim()
            .toUpperCase(java.util.Locale.ROOT)
            .replace('-', '_')
            .replace(' ', '_');
        if ("COAST".equals(normalized) || "BEACH".equals(normalized)) {
            return SHORE;
        }
        for (TerrainClass terrainClass : values()) {
            if (terrainClass.name()
                .equals(normalized)) {
                return terrainClass;
            }
        }
        return null;
    }
}
