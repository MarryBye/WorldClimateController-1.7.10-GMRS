package com.marrybye.worldclimatecontroller.catalog;

import java.util.Set;

import net.minecraft.world.WorldType;
import net.minecraft.world.biome.BiomeGenBase;

/**
 * Compatibility adapter for a terrain/biome generator. WCC never references optional generator mod classes directly:
 * adapters are registered by soft compat modules or by the generator mod itself through the public API.
 */
public interface GeneratorAdapter {

    String getId();

    /** Whether this adapter knows how to handle the given world type for the given seed. */
    boolean supports(WorldType type, long seed);

    /** Mode this adapter prefers when WCC owns the world; WRAP, NATIVE or PASSIVE. */
    GeneratorMode preferredMode();

    /** Terrain profile reported by the generator for a biome (fallback profile when unsupported). */
    GeneratorProfile profileFor(BiomeGenBase biome);

    /** Role-aware profile: generators that cannot natively place a biome in a role report nativeSupported=false. */
    GeneratorProfile profileFor(BiomeGenBase biome, BiomeRole role);

    /** Whether this generator can natively place the biome in the requested role. */
    boolean isBiomeSupportedForRole(BiomeGenBase biome, BiomeRole role);

    /** Biomes the generator natively knows how to build; empty set means none explicitly declared. */
    Set<BiomeGenBase> supportedBiomes();

    /** Whether another mod already replaced the biome source stack for this world type/seed. */
    boolean isForeignOwnerOfBiomeSource(WorldType type, long seed);
}
