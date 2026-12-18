package com.marrybye.worldclimatecontroller.api;

import net.minecraft.world.biome.BiomeGenBase;

/**
 * One preview column sample supplied by an optional preview data provider such as RWG. WCC combines these samples with
 * its own climate temperature and humidity map to build region and chunk cells.
 */
public final class PreviewColumn {

    public static final byte KIND_DEEP_OCEAN = 0;
    public static final byte KIND_OCEAN = 1;
    public static final byte KIND_COAST = 2;
    public static final byte KIND_LAND = 3;

    private final BiomeGenBase biome;
    private final float height;
    private final byte regionKind;

    public PreviewColumn(BiomeGenBase biome, float height, byte regionKind) {
        this.biome = biome;
        this.height = height;
        this.regionKind = regionKind < KIND_DEEP_OCEAN || regionKind > KIND_LAND ? KIND_LAND : regionKind;
    }

    public BiomeGenBase getBiome() {
        return biome;
    }

    /** Surface or seafloor height in world blocks. */
    public float getHeight() {
        return height;
    }

    public byte getRegionKind() {
        return regionKind;
    }
}
