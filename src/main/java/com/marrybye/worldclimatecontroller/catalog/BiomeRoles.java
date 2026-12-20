package com.marrybye.worldclimatecontroller.catalog;

import net.minecraft.world.biome.BiomeGenBase;

/** Role classification shared by the base selection layer, preview and audit. */
public final class BiomeRoles {

    private BiomeRoles() {}

    /**
     * Role of a biome id produced by the vanilla base selection layer (before hills/shore/river run) or by the final
     * stack when used by audit/preview.
     */
    public static BiomeRole roleForSource(BiomeGenBase biome, BiomeCatalog catalog) {
        if (biome == null) {
            return BiomeRole.LAND;
        }
        if (biome == BiomeGenBase.deepOcean) {
            return BiomeRole.DEEP_OCEAN;
        }
        if (biome == BiomeGenBase.ocean || biome == BiomeGenBase.frozenOcean) {
            return BiomeRole.OCEAN;
        }
        if (biome == BiomeGenBase.river || biome == BiomeGenBase.frozenRiver) {
            return BiomeRole.RIVER;
        }
        if (biome == BiomeGenBase.beach || biome == BiomeGenBase.coldBeach
            || biome == BiomeGenBase.stoneBeach
            || biome == BiomeGenBase.mushroomIslandShore) {
            return BiomeRole.COAST;
        }
        if (catalog != null) {
            BiomeDescriptor descriptor = catalog.getDescriptor(biome);
            if (descriptor != null) {
                if (descriptor.hasRole(BiomeRole.LAND)) {
                    return BiomeRole.LAND;
                }
                return descriptor.getPrimaryRole();
            }
        }
        return BiomeRole.LAND;
    }

    public static BiomeRole roleForDescriptor(BiomeDescriptor descriptor) {
        if (descriptor == null) {
            return BiomeRole.LAND;
        }
        if (descriptor.hasRole(BiomeRole.LAND)) {
            return BiomeRole.LAND;
        }
        return descriptor.getPrimaryRole();
    }
}
