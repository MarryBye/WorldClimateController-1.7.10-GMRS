package com.marrybye.worldclimatecontroller.compat;

import com.marrybye.worldclimatecontroller.Config;
import com.marrybye.worldclimatecontroller.WorldClimateController;

import cpw.mods.fml.common.Loader;

/**
 * Built-in descriptors for the biome-adding mods commonly installed alongside WCC. These are intentionally owned by
 * WCC itself (not by a separate bridge mod) so default WCC worlds and the shared preview know where those biomes
 * belong. All integrations are soft: each descriptor class is only entered when its mod is present, and reflection
 * keeps optional mod classes out of WCC's class references.
 */
public final class BuiltinModDescriptors {

    private BuiltinModDescriptors() {}

    public static void registerAll() {
        if (Loader.isModLoaded("BiomesOPlenty")) {
            try {
                int count = BiomesOPlentyDescriptors.registerAll();
                if (Config.debugLogging) {
                    WorldClimateController.LOG
                        .info("Registered {} built-in Biomes O' Plenty biome descriptors.", count);
                }
            } catch (Throwable t) {
                WorldClimateController.LOG.warn("Could not register built-in Biomes O' Plenty descriptors.", t);
            }
        }
        if (Loader.isModLoaded("Thaumcraft")) {
            try {
                int count = ThaumcraftDescriptors.registerAll();
                if (Config.debugLogging) {
                    WorldClimateController.LOG.info("Registered {} built-in Thaumcraft biome descriptors.", count);
                }
            } catch (Throwable t) {
                WorldClimateController.LOG.warn("Could not register built-in Thaumcraft descriptors.", t);
            }
        }
    }
}
