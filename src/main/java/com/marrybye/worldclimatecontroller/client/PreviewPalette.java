package com.marrybye.worldclimatecontroller.client;

import java.util.List;
import java.util.Locale;

import net.minecraft.world.biome.BiomeGenBase;
import net.minecraftforge.common.BiomeDictionary;

import com.marrybye.worldclimatecontroller.api.ClimateBands;
import com.marrybye.worldclimatecontroller.api.PreviewColumn;

/** Data colour ramps for the WCC preview modes. Colours are visualization values, not UI chrome. */
final class PreviewPalette {

    private PreviewPalette() {}

    static int colorForMode(PreviewCell cell, PreviewMode mode, float reliefShade) {
        if (cell == null) {
            return 0xFF202020;
        }
        if (cell.isError()) {
            return 0xFF501818;
        }
        switch (mode) {
            case RELIEF:
                return reliefColor(cell, reliefShade);
            case TEMPERATURE:
                return temperatureColor(cell.avgTemperature);
            case HEIGHT:
                return heightColor(cell);
            case BIOME:
            default:
                return biomeColor(cell);
        }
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
        float t = Math.max(-0.85F, Math.min(0.85F, temperature));
        int r;
        int g;
        int b;
        if (t < ClimateBands.TEMP_FROZEN_MAX) {
            float k = clamp01((t + 0.85F) / 0.40F);
            r = lerp(40, 140, k);
            g = lerp(120, 225, k);
            b = 255;
        } else if (t < ClimateBands.TEMP_COLD_MAX) {
            float k = (t - ClimateBands.TEMP_FROZEN_MAX) / 0.30F;
            r = lerp(60, 75, k);
            g = lerp(180, 195, k);
            b = lerp(235, 130, k);
        } else if (t < ClimateBands.TEMP_TEMPERATE_MAX) {
            float k = (t - ClimateBands.TEMP_COLD_MAX) / 0.35F;
            r = lerp(75, 165, k);
            g = lerp(195, 215, k);
            b = lerp(100, 65, k);
        } else if (t < ClimateBands.TEMP_WARM_MAX) {
            float k = (t - ClimateBands.TEMP_TEMPERATE_MAX) / 0.35F;
            r = lerp(220, 245, k);
            g = lerp(215, 145, k);
            b = lerp(60, 40, k);
        } else {
            float k = Math.min(1.0F, (t - ClimateBands.TEMP_WARM_MAX) / 0.30F);
            r = 245;
            g = lerp(125, 45, k);
            b = lerp(35, 30, k);
        }
        return argb(255, r, g, b);
    }

    private static int reliefColor(PreviewCell cell, float shade) {
        float sea = cell.seaLevel;
        if (cell.avgHeight <= sea) {
            float depth = Math.max(0.0F, sea - cell.avgHeight);
            float k = clamp01(depth / 32.0F);
            int r = lerp(108, 18, k);
            int g = lerp(194, 56, k);
            int b = lerp(214, 120, k);
            return shadeColor(argb(255, r, g, b), shade);
        }
        float elevation = cell.avgHeight - sea;
        float[] stops = { 0.0F, 2.0F, 12.0F, 24.0F, 38.0F, 52.0F };
        int[] colors = { 0xFFD8CC94, 0xFF78B25A, 0xFF5A9448, 0xFF8A8F78, 0xFFA8A8A0, 0xFFEEF3F7 };
        int color = sampleStops(stops, colors, elevation);
        return shadeColor(color, shade);
    }

    private static int heightColor(PreviewCell cell) {
        float h = cell.avgHeight;
        float sea = cell.seaLevel;
        if (h < sea) {
            int depth = Math.max(0, Math.round(sea - h));
            int band = Math.min(8, depth / 4);
            int[] colors = { 0xFFA9E2F2, 0xFF70C9EA, 0xFF45A9DF, 0xFF2C87CA, 0xFF2067AE, 0xFF194C8D, 0xFF14376E,
                0xFF102754, 0xFF0C1B3D };
            return colors[band];
        }
        int elevation = Math.max(0, Math.round(h - sea));
        int band = elevation / 4;
        int[] colors = { 0xFFD8D28E, 0xFFB8D970, 0xFF8AD45E, 0xFFBFD954, 0xFFEEDB4C, 0xFFF2B93F, 0xFFED8B3A, 0xFFE35D4A,
            0xFFD6528A, 0xFFE4A8D8 };
        if (band >= colors.length) {
            return 0xFFF4F7FB;
        }
        return colors[band];
    }

    private static int biomeColor(PreviewCell cell) {
        if (cell.waterFraction >= 0.5F || cell.dominantKind <= PreviewColumn.KIND_OCEAN) {
            int band = ClimateBands.temperatureBand(cell.avgTemperature);
            boolean deep = cell.dominantKind == PreviewColumn.KIND_DEEP_OCEAN;
            switch (band) {
                case ClimateBands.BAND_FROZEN:
                    return deep ? 0xFF79B6D9 : 0xFFB5E6FA;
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
        if (cell.dominantKind == PreviewColumn.KIND_COAST && cell.biomes.size() <= 1) {
            int band = ClimateBands.temperatureBand(cell.avgTemperature);
            if (band == ClimateBands.BAND_FROZEN) {
                return 0xFFD4EAF5;
            }
            BiomeGenBase base = cell.dominantBiome();
            if (base == BiomeGenBase.stoneBeach) {
                return 0xFF8C9298;
            }
            return 0xFFE8DA96;
        }

        List<PreviewCell.BiomeShare> shares = cell.biomes;
        if (shares.isEmpty()) {
            return 0xFF608040;
        }
        if (shares.size() == 1) {
            return colorForBiome(shares.get(0).biome, cell);
        }
        // Blend the listed biomes so a mixed region cell reflects its composition instead of hiding it.
        double weightSum = 0.0D;
        double r = 0.0D;
        double g = 0.0D;
        double b = 0.0D;
        int limit = Math.min(4, shares.size());
        for (int i = 0; i < limit; i++) {
            PreviewCell.BiomeShare share = shares.get(i);
            int color = colorForBiome(share.biome, cell);
            double weight = Math.max(0.01D, share.fraction);
            r += ((color >> 16) & 255) * weight;
            g += ((color >> 8) & 255) * weight;
            b += (color & 255) * weight;
            weightSum += weight;
        }
        if (weightSum <= 0.0D) {
            return colorForBiome(cell.dominantBiome(), cell);
        }
        return argb(
            255,
            (int) Math.round(r / weightSum),
            (int) Math.round(g / weightSum),
            (int) Math.round(b / weightSum));
    }

    private static int colorForBiome(BiomeGenBase base, PreviewCell cell) {
        if (base == null) {
            return 0xFF60A040;
        }
        String name = base.biomeName == null ? "" : base.biomeName.toLowerCase(Locale.ROOT);
        int tempBand = ClimateBands.temperatureBand(cell.avgTemperature);

        if (name.contains("vampire")) {
            return 0xFF7A389E;
        }
        if (name.contains("magical") || name.contains("eldritch") || name.contains("taint")) {
            return 0xFF9C5AC8;
        }
        if (name.contains("mushroom")) {
            return 0xFF9E6B88;
        }
        if (base.getEnableSnow() || BiomeDictionary.isBiomeOfType(base, BiomeDictionary.Type.SNOWY)) {
            if (name.contains("desert") || name.contains("ice") || name.contains("polar") || name.contains("frozen")) {
                return 0xFFF2F8FF;
            }
            if (name.contains("redwood")) {
                return 0xFFC5DCEB;
            }
            return 0xFFE2EFF8;
        }
        if (BiomeDictionary.isBiomeOfType(base, BiomeDictionary.Type.JUNGLE)) {
            return 0xFF1D7E36;
        }
        if (name.contains("oasis")) {
            return 0xFF4EC25E;
        }
        if (BiomeDictionary.isBiomeOfType(base, BiomeDictionary.Type.SWAMP)) {
            return 0xFF4B6E4A;
        }
        if (BiomeDictionary.isBiomeOfType(base, BiomeDictionary.Type.MESA)) {
            return 0xFFCC6A35;
        }
        if (BiomeDictionary.isBiomeOfType(base, BiomeDictionary.Type.SANDY)) {
            return 0xFFE6C265;
        }
        if (BiomeDictionary.isBiomeOfType(base, BiomeDictionary.Type.SAVANNA) || tempBand == ClimateBands.BAND_WARM) {
            return BiomeDictionary.isBiomeOfType(base, BiomeDictionary.Type.FOREST) ? 0xFF8AA83E : 0xFFB5AE47;
        }
        if (tempBand == ClimateBands.BAND_COLD || BiomeDictionary.isBiomeOfType(base, BiomeDictionary.Type.COLD)) {
            if (name.contains("redwood")) {
                return 0xFF3A6648;
            }
            if (name.contains("plains") || name.contains("tundra")) {
                return 0xFF6B8F65;
            }
            return 0xFF497856;
        }
        if (BiomeDictionary.isBiomeOfType(base, BiomeDictionary.Type.FOREST)) {
            return 0xFF3E9C3C;
        }
        return 0xFF6BB846;
    }

    private static int sampleStops(float[] stops, int[] colors, float value) {
        if (value <= stops[0]) {
            return colors[0];
        }
        for (int i = 0; i < stops.length - 1; i++) {
            if (value <= stops[i + 1]) {
                float t = (value - stops[i]) / (stops[i + 1] - stops[i]);
                int from = colors[i];
                int to = colors[i + 1];
                int r = Math.round(((from >> 16) & 255) * (1.0F - t) + ((to >> 16) & 255) * t);
                int g = Math.round(((from >> 8) & 255) * (1.0F - t) + ((to >> 8) & 255) * t);
                int b = Math.round((from & 255) * (1.0F - t) + (to & 255) * t);
                return argb(255, r, g, b);
            }
        }
        return colors[colors.length - 1];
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
