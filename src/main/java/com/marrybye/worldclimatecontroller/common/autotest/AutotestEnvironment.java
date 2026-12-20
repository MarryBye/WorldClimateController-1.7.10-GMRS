package com.marrybye.worldclimatecontroller.common.autotest;

import net.minecraft.world.biome.BiomeGenBase;

/**
 * Optional environment supplied by the host mod (or a probe-only jar) for catalog and classification data. The probe
 * itself never references WCC types so the same generic metrics code can run without the mod.
 */
interface AutotestEnvironment {

    String mode();

    String reason();

    String adapterId();

    String catalogHash();

    String terrainClass(BiomeGenBase biome);

    String role(BiomeGenBase biome);

    String provenance(BiomeGenBase biome);

    boolean isAccepted(BiomeGenBase biome);

    int candidateCount();

    String catalogJson(String worldTypeId);
}
