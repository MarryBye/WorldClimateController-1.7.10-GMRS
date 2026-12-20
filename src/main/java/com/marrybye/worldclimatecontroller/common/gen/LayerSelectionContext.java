package com.marrybye.worldclimatecontroller.common.gen;

import net.minecraft.world.biome.BiomeGenBase;

import com.marrybye.worldclimatecontroller.catalog.BiomeCatalog;
import com.marrybye.worldclimatecontroller.catalog.BiomeDescriptor;
import com.marrybye.worldclimatecontroller.catalog.BiomeRole;
import com.marrybye.worldclimatecontroller.catalog.BiomeRoles;
import com.marrybye.worldclimatecontroller.catalog.BiomeSelector;
import com.marrybye.worldclimatecontroller.catalog.PlacementContext;
import com.marrybye.worldclimatecontroller.catalog.SelectionMetrics;
import com.marrybye.worldclimatecontroller.catalog.SelectionResult;
import com.marrybye.worldclimatecontroller.catalog.TerrainClass;
import com.marrybye.worldclimatecontroller.core.ClimateMap;

/**
 * Thread-safe selection context used by {@link WccBaseLayer}. It owns the world's deterministic climate map and
 * selector; per-thread temporary arrays are confined to small fixed ThreadLocals owned by this context instance.
 */
public final class LayerSelectionContext {

    private final long seed;
    private final int dimensionId;
    private final String worldTypeId;
    private final ClimateMap climateMap;
    private final BiomeCatalog catalog;
    private final BiomeSelector selector;
    private final SelectionMetrics metrics;

    private final ThreadLocal<double[]> climateScratch = new ThreadLocal<double[]>() {

        @Override
        protected double[] initialValue() {
            return new double[2];
        }
    };

    public LayerSelectionContext(long seed, int dimensionId, String worldTypeId, ClimateMap climateMap,
        BiomeCatalog catalog, BiomeSelector selector, SelectionMetrics metrics) {
        this.seed = seed;
        this.dimensionId = dimensionId;
        this.worldTypeId = worldTypeId == null ? "default" : worldTypeId;
        this.climateMap = climateMap;
        this.catalog = catalog;
        this.selector = selector;
        this.metrics = metrics;
    }

    public long getSeed() {
        return seed;
    }

    public ClimateMap getClimateMap() {
        return climateMap;
    }

    public BiomeCatalog getCatalog() {
        return catalog;
    }

    public BiomeSelector getSelector() {
        return selector;
    }

    public BiomeRole roleForSource(BiomeGenBase source) {
        return BiomeRoles.roleForSource(source, catalog);
    }

    /** Selects the replacement base biome for one 4-block quart cell anchored at block coordinates. */
    public SelectionResult select(BiomeGenBase source, int blockX, int blockZ) {
        BiomeRole role = roleForSource(source);
        TerrainClass expectedClass = BiomeDescriptor.classifyTerrain(source, role);
        double[] out = climateScratch.get();
        climateMap.sampleClimate(blockX, blockZ, out);
        PlacementContext context = new PlacementContext(
            seed,
            dimensionId,
            worldTypeId,
            role,
            expectedClass,
            blockX,
            blockZ,
            out[0],
            out[1],
            source);
        return selector.select(context, metrics);
    }
}
