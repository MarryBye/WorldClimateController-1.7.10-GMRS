package com.marrybye.worldclimatecontroller;

import java.io.File;

import net.minecraftforge.common.config.Configuration;

import com.marrybye.worldclimatecontroller.core.ClimateParams;

/**
 * Standard Forge {@link Configuration}. World generation parameters here are only defaults for NEW worlds; loaded
 * worlds use values saved in {@link com.marrybye.worldclimatecontroller.common.world.WccWorldData}. The remaining
 * options are client visual and diagnostic settings.
 */
public final class Config {

    /** Default belt frequency for new worlds: 0 = widest belts, 100 = twice as frequent climate zones. */
    public static int climateVariation = ClimateParams.DEFAULT_CLIMATE_VARIATION;
    /** Default biome region size in blocks for new worlds. */
    public static int biomeRegionSize = 1600;
    /**
     * Client visual option: apply declarative descriptor grass/foliage/water colors through the biome color getters.
     */
    public static boolean biomeTintsEnabled = true;
    /** Write debug-level WCC diagnostic messages and catalog warnings to the log. Disabled by default. */
    public static boolean debugLogging = false;

    private static Configuration configuration;
    private static File configFile;

    private Config() {}

    public static void synchronizeConfiguration(File file) {
        configFile = file;
        configuration = new Configuration(file);
        configuration.load();

        int variationDefault = readLegacyInt("climate", "climateVariation", climateVariation);
        int regionDefault = readLegacyInt("placement", "biomeRegionSize", biomeRegionSize);
        boolean tintsDefault = readLegacyBoolean("tints", "biomeTintsEnabled", biomeTintsEnabled);
        boolean debugDefault = readLegacyBoolean("climate", "debugLogging", debugLogging);

        climateVariation = configuration.getInt(
            "climateVariation",
            "world",
            variationDefault,
            ClimateParams.MIN_CLIMATE_VARIATION,
            ClimateParams.MAX_CLIMATE_VARIATION,
            "Default climate belt frequency for NEW worlds only (0-100): 0 = widest calm belts, 100 = twice as frequent zones. Existing worlds use their saved value.");
        biomeRegionSize = configuration.getInt(
            "biomeRegionSize",
            "world",
            regionDefault,
            100,
            4000,
            "Default coherent biome region size in blocks for NEW worlds only (100-4000). Existing worlds use their saved value.");
        biomeTintsEnabled = configuration.getBoolean(
            "biomeTintsEnabled",
            "client",
            tintsDefault,
            "Client visual option: apply declarative WCC grass/foliage/water color overrides when descriptors declare them.");
        debugLogging = configuration.getBoolean(
            "debugLogging",
            "client",
            debugDefault,
            "Write debug-level WCC diagnostic messages and catalog warnings to the log.");
        if (configuration.hasChanged()) {
            configuration.save();
        }
    }

    private static int readLegacyInt(String category, String key, int fallback) {
        try {
            if (configuration.hasKey(category, key)) {
                return configuration.get(category, key, fallback)
                    .getInt();
            }
        } catch (Throwable ignored) {}
        return fallback;
    }

    private static boolean readLegacyBoolean(String category, String key, boolean fallback) {
        try {
            if (configuration.hasKey(category, key)) {
                return configuration.get(category, key, fallback)
                    .getBoolean(fallback);
            }
        } catch (Throwable ignored) {}
        return fallback;
    }

    public static void save() {
        if (configuration == null) {
            return;
        }
        configuration.get("world", "climateVariation", climateVariation)
            .set(climateVariation);
        configuration.get("world", "biomeRegionSize", biomeRegionSize)
            .set(biomeRegionSize);
        configuration.get("client", "biomeTintsEnabled", biomeTintsEnabled)
            .set(biomeTintsEnabled);
        configuration.get("client", "debugLogging", debugLogging)
            .set(debugLogging);
        configuration.save();
    }

    public static File getConfigDir() {
        return configFile == null ? null : configFile.getParentFile();
    }
}
