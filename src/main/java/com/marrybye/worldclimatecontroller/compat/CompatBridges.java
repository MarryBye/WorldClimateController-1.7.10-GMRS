package com.marrybye.worldclimatecontroller.compat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.marrybye.worldclimatecontroller.WorldClimateController;
import com.marrybye.worldclimatecontroller.catalog.BiomeDescriptor;

import cpw.mods.fml.common.Loader;

/**
 * Soft compat bridge registry. Each bridge is entered only when {@link Loader#isModLoaded(String)} reports the mod and
 * uses reflection inside the bridge so WCC has no compile-time or hard runtime dependency on optional biome mods. Auto
 * descriptors already cover arbitrary biome mods without a bridge; bridges only improve placement hints for known mods.
 */
public final class CompatBridges {

    private static volatile List<BiomeDescriptor> cached;

    private CompatBridges() {}

    public static List<BiomeDescriptor> collectDescriptors() {
        List<BiomeDescriptor> current = cached;
        if (current != null) {
            return current;
        }
        synchronized (CompatBridges.class) {
            current = cached;
            if (current != null) {
                return current;
            }
            List<BiomeDescriptor> collected = new ArrayList<BiomeDescriptor>();
            if (isLoaded("BiomesOPlenty")) {
                try {
                    collected.addAll(BiomesOPlentyDescriptors.build());
                } catch (Throwable throwable) {
                    WorldClimateController.LOG.warn(
                        "Could not build built-in Biomes O' Plenty descriptors; auto descriptors remain",
                        throwable);
                }
            }
            if (isLoaded("Thaumcraft")) {
                try {
                    collected.addAll(ThaumcraftDescriptors.build());
                } catch (Throwable throwable) {
                    WorldClimateController.LOG
                        .warn("Could not build built-in Thaumcraft descriptors; auto descriptors remain", throwable);
                }
            }
            cached = Collections.unmodifiableList(collected);
            return cached;
        }
    }

    private static boolean isLoaded(String modId) {
        try {
            return Loader.isModLoaded(modId);
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Test helper: forget cached bridge descriptors (e.g. between classloader-isolated test scenarios). */
    public static void clearCache() {
        synchronized (CompatBridges.class) {
            cached = null;
        }
    }
}
