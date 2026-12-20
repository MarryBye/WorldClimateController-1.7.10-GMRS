package com.marrybye.worldclimatecontroller.common.world;

import java.io.File;

import net.minecraft.world.WorldType;

import com.marrybye.worldclimatecontroller.catalog.BiomeCatalog;
import com.marrybye.worldclimatecontroller.catalog.BiomeCatalogBuilder;
import com.marrybye.worldclimatecontroller.catalog.GeneratorAdapter;
import com.marrybye.worldclimatecontroller.catalog.GeneratorAdapters;
import com.marrybye.worldclimatecontroller.catalog.GeneratorMode;
import com.marrybye.worldclimatecontroller.compat.CompatBridges;
import com.marrybye.worldclimatecontroller.core.ClimateMap;

/** Builds per-world runtime objects from saved/synced parameters and the current Forge biome registry. */
public final class RuntimeFactory {

    private RuntimeFactory() {}

    public static WccWorldRuntime create(WorldSyncInfo info, BiomeCatalog catalog, GeneratorAdapter adapter,
        ClimateMap reusableMap) {
        // Algorithm version wiring: worlds save the version they were created with. Version 1 is the current formula;
        // future algorithm changes must add a versioned branch before bumping ClimateParams.CURRENT_ALGORITHM_VERSION.
        if ((info.getMode() == GeneratorMode.WRAP || info.getMode() == GeneratorMode.NATIVE)
            && info.getAlgorithmVersion()
                != com.marrybye.worldclimatecontroller.core.ClimateParams.CURRENT_ALGORITHM_VERSION) {
            com.marrybye.worldclimatecontroller.WorldClimateController.LOG.warn(
                "WCC world uses saved climate algorithmVersion {} but this build implements version {}; using the implemented version (add a versioned branch before bumping the algorithm)",
                info.getAlgorithmVersion(),
                com.marrybye.worldclimatecontroller.core.ClimateParams.CURRENT_ALGORITHM_VERSION);
        }
        ClimateMap map;
        if (info.getMode() == GeneratorMode.WRAP || info.getMode() == GeneratorMode.NATIVE) {
            if (reusableMap != null && reusableMap.getSeed() == info.getSeed()
                && reusableMap.getDimensionId() == 0
                && reusableMap.getParams()
                    .equals(info.getClimateParams())) {
                map = reusableMap;
            } else {
                map = new ClimateMap(info.getSeed(), 0, info.getClimateParams());
            }
        } else {
            map = null;
        }
        return new WccWorldRuntime(info, catalog, adapter, map);
    }

    public static WccWorldRuntime createServerRuntime(WccWorldData data, WorldType worldType, long seed,
        BiomeCatalog catalog, GeneratorAdapter adapter, ClimateMap reusableMap) {
        WorldSyncInfo info = data.toSyncInfo(seed, worldType);
        GeneratorAdapter effectiveAdapter = adapter != null ? adapter : GeneratorAdapters.select(worldType, seed);
        if (info.getMode() == GeneratorMode.WRAP && effectiveAdapter == null) {
            // Safety: WRAP is never allowed without a generator adapter; fall back to PASSIVE.
            info = info.withModeAndReason(GeneratorMode.PASSIVE, "unsupported-world-type");
        }
        return create(info, catalog, effectiveAdapter, reusableMap);
    }

    public static BiomeCatalog buildCatalog(File configDir) {
        return BiomeCatalogBuilder.build(configDir, CompatBridges.collectDescriptors());
    }
}
