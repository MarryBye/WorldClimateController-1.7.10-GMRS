package com.marrybye.worldclimatecontroller.catalog;

import net.minecraft.world.biome.BiomeGenBase;

/** Result of one biome selection including audit flags for soft expansions, rare pass and vanilla fallback. */
public final class SelectionResult {

    private final BiomeDescriptor descriptor;
    private final BiomeGenBase biome;
    private final boolean vanillaFallback;
    private final boolean expandedTerrainClass;
    private final boolean relaxedClimate;
    private final boolean rareSelection;
    private final int terrainClassCost;
    private final double climatePenalty;

    public SelectionResult(BiomeDescriptor descriptor, BiomeGenBase biome, boolean vanillaFallback,
        boolean expandedTerrainClass, boolean relaxedClimate, boolean rareSelection, int terrainClassCost,
        double climatePenalty) {
        this.descriptor = descriptor;
        this.biome = biome;
        this.vanillaFallback = vanillaFallback;
        this.expandedTerrainClass = expandedTerrainClass;
        this.relaxedClimate = relaxedClimate;
        this.rareSelection = rareSelection;
        this.terrainClassCost = terrainClassCost;
        this.climatePenalty = climatePenalty;
    }

    public BiomeDescriptor getDescriptor() {
        return descriptor;
    }

    public BiomeGenBase getBiome() {
        return biome;
    }

    public boolean isVanillaFallback() {
        return vanillaFallback;
    }

    public boolean isExpandedTerrainClass() {
        return expandedTerrainClass;
    }

    public boolean isRelaxedClimate() {
        return relaxedClimate;
    }

    public boolean isRareSelection() {
        return rareSelection;
    }

    public int getTerrainClassCost() {
        return terrainClassCost;
    }

    public double getClimatePenalty() {
        return climatePenalty;
    }

    public static SelectionResult vanillaFallback(BiomeGenBase source, String reason) {
        return new SelectionResult(null, source, true, false, false, false, 0, 0.0D);
    }
}
