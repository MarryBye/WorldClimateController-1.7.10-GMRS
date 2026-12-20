package com.marrybye.worldclimatecontroller.catalog;

import java.util.Collections;
import java.util.Set;

import net.minecraft.world.WorldType;
import net.minecraft.world.biome.BiomeGenBase;

/**
 * Vanilla 1.7.10 terrain generator adapter.
 *
 * <p>
 * Source verification (Forge 1.7.10): {@code ChunkProviderGenerate.func_147424_a} reads
 * {@code WorldChunkManager.getBiomesForGeneration} (layer 0) and uses each biome's {@code rootHeight} /
 * {@code heightVariation} through step noise, so biome relief data comes from the biome itself. Replacing only base
 * biome selection before {@code GenLayerHills}/{@code GenLayerShore}/{@code GenLayerRiverMix} therefore produces
 * terrain consistent with the selected biome. {@code WorldType.DEFAULT}, {@code LARGE_BIOMES} and
 * {@code AMPLIFIED} all share {@code GenLayer.initializeAllBiomeGenerators} and are supported in WRAP mode; other
 * world types get PASSIVE.
 */
public final class VanillaGeneratorAdapter implements GeneratorAdapter {

    public static final String ID = "vanilla";
    private static final Set<BiomeGenBase> SUPPORTED = Collections.emptySet();

    @Override
    public String getId() {
        return ID;
    }

    @Override
    public boolean supports(WorldType type, long seed) {
        return type == WorldType.DEFAULT || type == WorldType.LARGE_BIOMES || type == WorldType.AMPLIFIED;
    }

    @Override
    public GeneratorMode preferredMode() {
        return GeneratorMode.WRAP;
    }

    @Override
    public GeneratorProfile profileFor(BiomeGenBase biome) {
        return profileFor(biome, BiomeRole.LAND);
    }

    @Override
    public GeneratorProfile profileFor(BiomeGenBase biome, BiomeRole role) {
        BiomeRole effectiveRole = role == null ? BiomeRole.LAND : role;
        TerrainClass terrainClass = BiomeDescriptor.classifyTerrain(biome, effectiveRole);
        if (biome == null) {
            return new GeneratorProfile(terrainClass, false, "null-biome");
        }
        boolean supported = isBiomeSupportedForRole(biome, effectiveRole);
        return new GeneratorProfile(
            terrainClass,
            supported,
            supported ? "" : "vanilla base layer cannot safely place this biome in role " + effectiveRole);
    }

    @Override
    public boolean isBiomeSupportedForRole(BiomeGenBase biome, BiomeRole role) {
        if (biome == null) {
            return false;
        }
        BiomeRole effectiveRole = role == null ? BiomeRole.LAND : role;
        if (effectiveRole == BiomeRole.LAND) {
            // Vanilla heights and block generation read rootHeight/heightVariation and the biome instance itself,
            // so land biomes from any mod work natively in the vanilla stack.
            return true;
        }
        if (effectiveRole == BiomeRole.OCEAN || effectiveRole == BiomeRole.DEEP_OCEAN) {
            // GenLayerShore/GenLayerRiverMix use GenLayer.isBiomeOceanic and explicit vanilla ocean id checks.
            // Only vanilla ocean biomes are guaranteed to survive the untouched downstream vanilla layers.
            return biome == BiomeGenBase.ocean || biome == BiomeGenBase.deepOcean || biome == BiomeGenBase.frozenOcean;
        }
        if (effectiveRole == BiomeRole.RIVER) {
            return biome == BiomeGenBase.river || biome == BiomeGenBase.frozenRiver;
        }
        if (effectiveRole == BiomeRole.COAST) {
            return biome == BiomeGenBase.beach || biome == BiomeGenBase.coldBeach
                || biome == BiomeGenBase.stoneBeach
                || biome == BiomeGenBase.mushroomIslandShore;
        }
        return false;
    }

    @Override
    public Set<BiomeGenBase> supportedBiomes() {
        // All registered land biomes are supported dynamically; water roles are checked by isBiomeSupportedForRole.
        return SUPPORTED;
    }

    @Override
    public boolean isForeignOwnerOfBiomeSource(WorldType type, long seed) {
        return ForeignOwnerTracker.isForeign(seed, type == null ? "default" : type.getWorldTypeName());
    }
}
