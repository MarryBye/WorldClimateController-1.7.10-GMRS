package com.marrybye.worldclimatecontroller.catalog;

/** Terrain profile a generator reports for a biome, including its fallback when the generator lacks native support. */
public final class GeneratorProfile {

    private final TerrainClass terrainClass;
    private final boolean nativeSupported;
    private final String note;

    public GeneratorProfile(TerrainClass terrainClass, boolean nativeSupported, String note) {
        this.terrainClass = terrainClass == null ? TerrainClass.PLAINS : terrainClass;
        this.nativeSupported = nativeSupported;
        this.note = note == null ? "" : note;
    }

    public TerrainClass getTerrainClass() {
        return terrainClass;
    }

    public boolean isNativeSupported() {
        return nativeSupported;
    }

    public String getNote() {
        return note;
    }
}
