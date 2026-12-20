package com.marrybye.worldclimatecontroller.common;

import java.util.Collections;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.world.biome.BiomeGenBase;

import com.marrybye.worldclimatecontroller.WorldClimateController;

/**
 * Reports biome ids encountered in the base selection layer that have no descriptor/source biome, one time per biome
 * per session, and remembers what was already reported so the log is not flooded once per chunk.
 */
public final class UnknownBiomeReporter {

    private static final Set<String> REPORTED = Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());

    private UnknownBiomeReporter() {}

    public static void reportUnknown(BiomeGenBase source, int sourceId, BiomeGenBase replacement) {
        String sourceKey = source == null ? "id:" + sourceId : sourceId + ":" + source.biomeName;
        if (REPORTED.add(sourceKey)) {
            String sourceName = source == null || source.biomeName == null ? "Biome id " + sourceId
                : source.biomeName + " (id " + sourceId + ")";
            String replacementName = replacement == null || replacement.biomeName == null ? "unknown"
                : replacement.biomeName + " (id " + replacement.biomeID + ")";
            WorldClimateController.LOG.warn(
                "Biome {} cannot appear because WorldClimateController does not know about it; substituting biome {} instead.",
                sourceName,
                replacementName);
        }
    }

    public static boolean wasReported(BiomeGenBase source, int sourceId) {
        String sourceKey = source == null ? "id:" + sourceId : sourceId + ":" + source.biomeName;
        return REPORTED.contains(sourceKey);
    }

    public static void clear() {
        REPORTED.clear();
    }
}
