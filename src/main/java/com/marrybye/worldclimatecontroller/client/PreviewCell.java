package com.marrybye.worldclimatecontroller.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.world.biome.BiomeGenBase;

/** Aggregated samples for one region or chunk cell in the WCC preview map. */
final class PreviewCell {

    static final class BiomeShare {

        final BiomeGenBase biome;
        final int count;
        final float fraction;

        BiomeShare(BiomeGenBase biome, int count, float fraction) {
            this.biome = biome;
            this.count = count;
            this.fraction = fraction;
        }
    }

    final List<BiomeShare> biomes;
    final int sampleCount;
    final float avgTemperature;
    final float minTemperature;
    final float maxTemperature;
    final float avgHumidity;
    final float minHumidity;
    final float maxHumidity;
    final float avgHeight;
    final float minHeight;
    final float maxHeight;
    final byte dominantKind;
    final float waterFraction;
    final int seaLevel;
    final String error;

    PreviewCell(List<BiomeShare> biomes, int sampleCount, float avgTemperature, float minTemperature,
        float maxTemperature, float avgHumidity, float minHumidity, float maxHumidity, float avgHeight, float minHeight,
        float maxHeight, byte dominantKind, float waterFraction, int seaLevel, String error) {
        this.biomes = Collections.unmodifiableList(new ArrayList<BiomeShare>(biomes));
        this.sampleCount = sampleCount;
        this.avgTemperature = avgTemperature;
        this.minTemperature = minTemperature;
        this.maxTemperature = maxTemperature;
        this.avgHumidity = avgHumidity;
        this.minHumidity = minHumidity;
        this.maxHumidity = maxHumidity;
        this.avgHeight = avgHeight;
        this.minHeight = minHeight;
        this.maxHeight = maxHeight;
        this.dominantKind = dominantKind;
        this.waterFraction = waterFraction;
        this.seaLevel = seaLevel;
        this.error = error;
    }

    static PreviewCell error(String message, int seaLevel) {
        return new PreviewCell(
            new ArrayList<BiomeShare>(),
            0,
            0.0F,
            0.0F,
            0.0F,
            0.0F,
            0.0F,
            0.0F,
            seaLevel,
            seaLevel,
            seaLevel,
            (byte) 3,
            0.0F,
            seaLevel,
            message == null ? "Unknown error" : message);
    }

    boolean isError() {
        return error != null;
    }

    BiomeGenBase dominantBiome() {
        return biomes.isEmpty() ? null : biomes.get(0).biome;
    }

    boolean spansTemperature() {
        return sampleCount > 0 && maxTemperature - minTemperature > 0.002F;
    }

    boolean spansHeight() {
        return sampleCount > 0 && maxHeight - minHeight > 0.05F;
    }

    boolean spansHumidity() {
        return sampleCount > 0 && maxHumidity - minHumidity > 0.002F;
    }
}
