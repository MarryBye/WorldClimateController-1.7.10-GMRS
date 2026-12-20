package com.marrybye.worldclimatecontroller.common.world;

import java.io.File;

import com.marrybye.worldclimatecontroller.catalog.BiomeCatalog;
import com.marrybye.worldclimatecontroller.catalog.GeneratorAdapter;
import com.marrybye.worldclimatecontroller.catalog.GeneratorMode;
import com.marrybye.worldclimatecontroller.common.gen.LayerSelectionContext;
import com.marrybye.worldclimatecontroller.core.ClimateParams;

/**
 * Server-side plan prepared at {@code FMLServerAboutToStartEvent}, before the first {@code WorldChunkManager} and
 * its {@code GenLayer} stack are constructed. It carries the pre-read save data decision, saved parameters, catalog
 * and effective mode through the {@code InitBiomeGens} hook to {@code WorldEvent.Load}.
 */
public final class PreparedWorld {

    public final Thread prepareThread;
    public final File worldDir;
    public final File configDir;
    public final boolean existingWorld;
    public final boolean hasSavedData;
    public final BiomeCatalog catalog;
    public final ClimateParams params;
    public final int biomeRegionSize;
    public final String catalogHash;
    public final boolean explicitWrap;
    public final GeneratorMode initialMode;
    public final String initialReason;

    public volatile GeneratorMode effectiveMode;
    public volatile String effectiveReason;
    public volatile boolean consumed;
    public volatile boolean layerInjected;
    public volatile boolean spawnListApplied;
    public volatile WccWorldRuntime activeRuntime;
    public volatile GeneratorAdapter activeAdapter;
    public volatile LayerSelectionContext activeSelectionContext;

    public PreparedWorld(Thread prepareThread, File worldDir, File configDir, boolean existingWorld,
        boolean hasSavedData, BiomeCatalog catalog, ClimateParams params, int biomeRegionSize, String catalogHash,
        boolean explicitWrap, GeneratorMode initialMode, String initialReason) {
        this.prepareThread = prepareThread;
        this.worldDir = worldDir;
        this.configDir = configDir;
        this.existingWorld = existingWorld;
        this.hasSavedData = hasSavedData;
        this.catalog = catalog;
        this.params = params;
        this.biomeRegionSize = biomeRegionSize;
        this.catalogHash = catalogHash == null ? "" : catalogHash;
        this.explicitWrap = explicitWrap;
        this.initialMode = initialMode;
        this.initialReason = initialReason;
        this.effectiveMode = initialMode;
        this.effectiveReason = initialReason;
    }

    /** Creates the runtime used by the wrapped base layer for this world construction. */
    public WccWorldRuntime createRuntime(long seed, String worldTypeId, GeneratorAdapter adapter) {
        WorldSyncInfo info = new WorldSyncInfo(
            seed,
            worldTypeId,
            effectiveMode,
            params.getAlgorithmVersion(),
            params.getClimateVariation(),
            biomeRegionSize,
            catalogHash,
            effectiveReason,
            explicitWrap);
        WccWorldRuntime runtime = RuntimeFactory.create(info, catalog, adapter, null);
        this.activeRuntime = runtime;
        this.activeAdapter = adapter;
        this.activeSelectionContext = runtime.getLayerContext();
        return runtime;
    }
}
