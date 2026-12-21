package com.marrybye.worldclimatecontroller.common.world;

import com.marrybye.worldclimatecontroller.catalog.BiomeCatalog;
import com.marrybye.worldclimatecontroller.catalog.BiomeSelector;
import com.marrybye.worldclimatecontroller.catalog.GeneratorAdapter;
import com.marrybye.worldclimatecontroller.catalog.GeneratorMode;
import com.marrybye.worldclimatecontroller.common.gen.LayerSelectionContext;
import com.marrybye.worldclimatecontroller.core.ClimateMap;

/** Attached per-world runtime state: world mode, saved parameters, catalog, selector and deterministic climate map. */
public final class WccWorldRuntime implements AutoCloseable {

    private volatile WorldSyncInfo syncInfo;
    private final BiomeCatalog catalog;
    private final GeneratorAdapter adapter;
    private final ClimateMap climateMap;
    private final LayerSelectionContext layerContext;

    public WccWorldRuntime(WorldSyncInfo syncInfo, BiomeCatalog catalog, GeneratorAdapter adapter,
        ClimateMap climateMap) {
        this.syncInfo = syncInfo;
        this.catalog = catalog;
        this.adapter = adapter;
        this.climateMap = climateMap;
        if (climateMap != null) {
            BiomeSelector selector = adapter == null ? null
                : new BiomeSelector(catalog, adapter, syncInfo.getBiomeRegionSize());
            this.layerContext = new LayerSelectionContext(
                syncInfo.getSeed(),
                0,
                syncInfo.getWorldTypeId(),
                climateMap,
                catalog,
                selector,
                null);
        } else {
            this.layerContext = null;
        }
    }

    public WorldSyncInfo getSyncInfo() {
        return syncInfo;
    }

    public void updateSyncInfo(WorldSyncInfo newInfo) {
        if (newInfo != null) {
            this.syncInfo = newInfo;
        }
    }

    public GeneratorMode getMode() {
        return syncInfo.getMode();
    }

    public BiomeCatalog getCatalog() {
        return catalog;
    }

    public GeneratorAdapter getAdapter() {
        return adapter;
    }

    public ClimateMap getClimateMap() {
        return climateMap;
    }

    public LayerSelectionContext getLayerContext() {
        return layerContext;
    }

    public boolean usesWccClimate() {
        return getMode() == GeneratorMode.WRAP || getMode() == GeneratorMode.NATIVE;
    }

    @Override
    public void close() {
        if (climateMap != null) {
            climateMap.close();
        }
    }
}
