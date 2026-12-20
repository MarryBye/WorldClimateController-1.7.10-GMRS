package com.marrybye.worldclimatecontroller.compat;

/**
 * Legacy entry point kept for compatibility with older WCC builds. Built-in Biomes O' Plenty and Thaumcraft
 * descriptors now live in {@link CompatBridges} and are merged by the catalog builder; this method simply warms the
 * cached bridge list so callers from previous versions keep compiling.
 */
public final class BuiltinModDescriptors {

    private BuiltinModDescriptors() {}

    public static void registerAll() {
        CompatBridges.collectDescriptors();
    }
}
