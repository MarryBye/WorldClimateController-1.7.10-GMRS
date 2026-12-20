package com.marrybye.worldclimatecontroller.client;

import java.util.Locale;

import net.minecraft.world.biome.BiomeGenBase;
import net.minecraftforge.common.BiomeDictionary;

import com.marrybye.worldclimatecontroller.api.ClimateBands;
import com.marrybye.worldclimatecontroller.api.PreviewColumn;

/** Data colour ramps for the WCC preview modes. Colours are visualization values, not UI chrome. */
final class PreviewPalette {

    /** Continuous temperature ramp over the full WCC [-1, 1] scale (frozen through hot). */
    private static final double[] TEMPERATURE_STOPS = { -1.00D, -0.78D, -0.45D, -0.15D, 0.00D, 0.20D, 0.38D, 0.55D,
        0.78D, 1.00D };
    private static final int[] TEMPERATURE_COLORS = { 0xFF241A5C, 0xFF2E5A9E, 0xFF5AA8E6, 0xFF55B7B7, 0xFF4FA77A,
        0xFF78BE5A, 0xFFB9C84A, 0xFFE7A637, 0xFFDC5F2D, 0xFFA61B2B };

    private PreviewPalette() {}

    static int colorForSample(BiomeGenBase biome, float temperature, float height, byte kind, int seaLevel,
        PreviewMode mode, float shade) {
        switch (mode) {
            case RELIEF:
                return reliefColor(height, seaLevel, shade);
            case TEMPERATURE:
                return temperatureColor(temperature);
            case HEIGHT:
                return heightColor(height, seaLevel);
            case BIOME:
            default:
                return biomeColor(biome, temperature, kind);
        }
    }

    static int applyShade(int color, float shade) {
        return shadeColor(color, shade);
    }

    static int placeholderColor() {
        return 0xFF202020;
    }

    static int structureColor(String typeId) {
        if (typeId == null) {
            return 0xFFFFFFFF;
        }
        if ("monument".equals(typeId)) {
            return 0xFF00FFD0;
        }
        if ("shipwreck".equals(typeId)) {
            return 0xFFD98B38;
        }
        if ("ocean_ruins".equals(typeId)) {
            return 0xFF5CE6FF;
        }
        if ("village".equals(typeId)) {
            return 0xFFFFE53B;
        }
        if ("scattered".equals(typeId)) {
            return 0xFFE65CE6;
        }
        return 0xFFFFFFFF;
    }

    private static int temperatureColor(float temperature) {
        double t = Math.max(-1.0D, Math.min(1.0D, temperature));
        int color = sampleStops(TEMPERATURE_STOPS, TEMPERATURE_COLORS, t);
        // Slightly brighten the exact snow/freeze band core so frozen belts remain readable next to cold blue.
        if (t <= ClimateBands.TEMP_FROZEN_MAX) {
            return blend(color, 0xFFCDEBFF, 0.08D);
        }
        return color;
    }

    private static int reliefColor(float height, int sea, float shade) {
        if (height <= sea) {
            float depth = Math.max(0.0F, sea - height);
            float k = clamp01(depth / 32.0F);
            int r = lerp(108, 18, k);
            int g = lerp(194, 56, k);
            int b = lerp(214, 120, k);
            return shadeColor(argb(255, r, g, b), shade);
        }
        float elevation = height - sea;
        float[] stops = { 0.0F, 2.0F, 12.0F, 24.0F, 38.0F, 52.0F };
        int[] colors = { 0xFFD8CC94, 0xFF78B25A, 0xFF5A9448, 0xFF8A8F78, 0xFFA8A8A0, 0xFFEEF3F7 };
        int color = sampleStops(stops, colors, elevation);
        return shadeColor(color, shade);
    }

    private static int heightColor(float height, int sea) {
        if (height < sea) {
            int depth = Math.max(0, Math.round(sea - height));
            int band = Math.min(8, depth / 4);
            int[] colors = { 0xFFA9E2F2, 0xFF70C9EA, 0xFF45A9DF, 0xFF2C87CA, 0xFF2067AE, 0xFF194C8D, 0xFF14376E,
                0xFF102754, 0xFF0C1B3D };
            return colors[band];
        }
        int elevation = Math.max(0, Math.round(height - sea));
        int band = elevation / 4;
        int[] colors = { 0xFFD8D28E, 0xFFB8D970, 0xFF8AD45E, 0xFFBFD954, 0xFFEEDB4C, 0xFFF2B93F, 0xFFED8B3A, 0xFFE35D4A,
            0xFFD6528A, 0xFFE4A8D8 };
        if (band >= colors.length) {
            return 0xFFF4F7FB;
        }
        return colors[band];
    }

    private static int biomeColor(BiomeGenBase biome, float temperature, byte kind) {
        if (kind <= PreviewColumn.KIND_OCEAN) {
            int band = ClimateBands.temperatureBand(temperature);
            boolean deep = kind == PreviewColumn.KIND_DEEP_OCEAN;
            switch (band) {
                case ClimateBands.BAND_FROZEN:
                    return deep ? 0xFF4F94C4 : 0xFF8FD3F0;
                case ClimateBands.BAND_COLD:
                    return deep ? 0xFF1A3A70 : 0xFF2C5DA6;
                case ClimateBands.BAND_TEMPERATE:
                    return deep ? 0xFF184B8C : 0xFF2B74C8;
                case ClimateBands.BAND_WARM:
                    return deep ? 0xFF1B6C8C : 0xFF2897BA;
                default:
                    return 0xFF34CFC8;
            }
        }
        if (kind == PreviewColumn.KIND_COAST) {
            int band = ClimateBands.temperatureBand(temperature);
            if (band == ClimateBands.BAND_FROZEN) {
                return 0xFFD4EAF5;
            }
            if (biome == BiomeGenBase.stoneBeach) {
                return 0xFF8C9298;
            }
            return 0xFFE8DA96;
        }
        return colorForBiome(biome, temperature);
    }

    private static int colorForBiome(BiomeGenBase base, float avgTemperature) {
        if (base == null) {
            return 0xFF60A040;
        }
        String name = base.biomeName == null ? "" : base.biomeName.toLowerCase(Locale.ROOT);
        int tempBand = ClimateBands.temperatureBand(avgTemperature);

        if (name.contains("vampire")) {
            return 0xFF7A389E;
        }
        if (name.contains("magical") || name.contains("eldritch") || name.contains("taint")) {
            return 0xFF9C5AC8;
        }
        if (name.contains("mushroom")) {
            return 0xFF9E6B88;
        }
        boolean snowy = base.getEnableSnow() || safeBiomeType(base, BiomeDictionary.Type.SNOWY);
        if (snowy || tempBand == ClimateBands.BAND_FROZEN) {
            if (name.contains("glacier") || name.contains("arctic") || name.contains("polar")) {
                return 0xFFD6ECF9;
            }
            if (name.contains("ice") || name.contains("frozen") || name.contains("snow")) {
                return 0xFFF2F8FF;
            }
            if (name.contains("redwood")) {
                return 0xFFB8D4E8;
            }
            if (tempBand == ClimateBands.BAND_FROZEN) {
                return 0xFFE2F1FB;
            }
            return 0xFFC9DDE8;
        }
        if (safeBiomeType(base, BiomeDictionary.Type.JUNGLE)) {
            return 0xFF1D7E36;
        }
        if (name.contains("oasis")) {
            return 0xFF4EC25E;
        }
        if (safeBiomeType(base, BiomeDictionary.Type.SWAMP)) {
            return 0xFF4B6E4A;
        }
        if (safeBiomeType(base, BiomeDictionary.Type.MESA)) {
            return 0xFFCC6A35;
        }
        if (safeBiomeType(base, BiomeDictionary.Type.SANDY)) {
            return 0xFFE6C265;
        }
        if (safeBiomeType(base, BiomeDictionary.Type.SAVANNA) || tempBand == ClimateBands.BAND_WARM) {
            return safeBiomeType(base, BiomeDictionary.Type.FOREST) ? 0xFF8AA83E : 0xFFB5AE47;
        }
        if (tempBand == ClimateBands.BAND_COLD || safeBiomeType(base, BiomeDictionary.Type.COLD)) {
            if (name.contains("redwood")) {
                return 0xFF3A6648;
            }
            if (name.contains("plains") || name.contains("tundra")) {
                return 0xFF6B8F65;
            }
            if (name.contains("taiga") || name.contains("conifer") || name.contains("spruce")) {
                return 0xFF3F7252;
            }
            return 0xFF497856;
        }
        if (safeBiomeType(base, BiomeDictionary.Type.FOREST)) {
            return 0xFF3E9C3C;
        }
        return 0xFF6BB846;
    }

    private static boolean safeBiomeType(BiomeGenBase biome, BiomeDictionary.Type type) {
        try {
            return BiomeDictionary.isBiomeRegistered(biome) && BiomeDictionary.isBiomeOfType(biome, type);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static int sampleStops(float[] stops, int[] colors, float value) {
        if (value <= stops[0]) {
            return colors[0];
        }
        for (int i = 0; i < stops.length - 1; i++) {
            if (value <= stops[i + 1]) {
                float t = (value - stops[i]) / (stops[i + 1] - stops[i]);
                return blend(colors[i], colors[i + 1], t);
            }
        }
        return colors[colors.length - 1];
    }

    private static int sampleStops(double[] stops, int[] colors, double value) {
        if (value <= stops[0]) {
            return colors[0];
        }
        for (int i = 0; i < stops.length - 1; i++) {
            if (value <= stops[i + 1]) {
                double t = (value - stops[i]) / (stops[i + 1] - stops[i]);
                return blend(colors[i], colors[i + 1], t);
            }
        }
        return colors[colors.length - 1];
    }

    private static int blend(int from, int to, double t) {
        double k = Math.max(0.0D, Math.min(1.0D, t));
        int r = (int) Math.round(((from >> 16) & 255) * (1.0D - k) + ((to >> 16) & 255) * k);
        int g = (int) Math.round(((from >> 8) & 255) * (1.0D - k) + ((to >> 8) & 255) * k);
        int b = (int) Math.round((from & 255) * (1.0D - k) + (to & 255) * k);
        return argb(255, r, g, b);
    }

    private static int shadeColor(int color, float shade) {
        if (shade == 1.0F) {
            return color;
        }
        int r = Math.max(0, Math.min(255, Math.round(((color >> 16) & 255) * shade)));
        int g = Math.max(0, Math.min(255, Math.round(((color >> 8) & 255) * shade)));
        int b = Math.max(0, Math.min(255, Math.round((color & 255) * shade)));
        return argb(255, r, g, b);
    }

    private static int argb(int a, int r, int g, int b) {
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static int lerp(int a, int b, float t) {
        return a + Math.round((b - a) * t);
    }

    private static float clamp01(float value) {
        return value < 0.0F ? 0.0F : (value > 1.0F ? 1.0F : value);
    }
}
