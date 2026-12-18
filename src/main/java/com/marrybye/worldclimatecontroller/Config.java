package com.marrybye.worldclimatecontroller;

import java.io.File;

import net.minecraftforge.common.config.Configuration;

/** Forge configuration facade for WorldClimateController. */
public final class Config {

    private static Configuration configuration;
    private static File configFile;

    /** Climate noise frequency scale, 0 = exact 26.4 scale, 100 = 2x more varied regions. */
    public static int climateVariation = 25;
    public static boolean debugLogging = false;

    private Config() {}

    public static void synchronizeConfiguration(File file) {
        configFile = file;
        configuration = new Configuration(file);
        configuration.load();
        climateVariation = configuration
            .getInt("climateVariation", "climate", climateVariation, 0, 100, "Climate region frequency scale (0-100).");
        debugLogging = configuration
            .getBoolean("debugLogging", "climate", debugLogging, "Write WCC diagnostic messages to the log.");
        if (configuration.hasChanged()) {
            configuration.save();
        }
    }

    public static void save() {
        if (configuration == null) {
            return;
        }
        configuration.get("climate", "climateVariation", climateVariation)
            .set(climateVariation);
        configuration.get("climate", "debugLogging", debugLogging)
            .set(debugLogging);
        configuration.save();
    }

    public static File getConfigFile() {
        return configFile;
    }
}
