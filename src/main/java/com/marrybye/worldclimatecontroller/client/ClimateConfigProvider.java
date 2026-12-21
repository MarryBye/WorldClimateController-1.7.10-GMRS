package com.marrybye.worldclimatecontroller.client;

import com.marrybye.mbui.api.MbConfigCategory;
import com.marrybye.mbui.api.MbConfigScreenBuilder;
import com.marrybye.mbui.api.MbConfigScreenProvider;
import com.marrybye.mbui.ui.UiIcons;
import com.marrybye.worldclimatecontroller.Config;
import com.marrybye.worldclimatecontroller.WorldClimateController;
import com.marrybye.worldclimatecontroller.core.ClimateParams;

public class ClimateConfigProvider implements MbConfigScreenProvider {

    @Override
    public String getModId() {
        return WorldClimateController.MODID;
    }

    @Override
    public String getTitleKey() {
        return "config.worldclimatecontroller.title";
    }

    @Override
    public void build(MbConfigScreenBuilder builder) {
        MbConfigCategory climate = builder
            .category("climate", "config.worldclimatecontroller.category.climate", UiIcons.THERMOSTAT);
        builder.integer(
            climate,
            "config.worldclimatecontroller.climateVariation",
            "config.worldclimatecontroller.climateVariation.tooltip",
            () -> Config.climateVariation,
            value -> Config.climateVariation = value,
            ClimateParams.DEFAULT_CLIMATE_VARIATION,
            ClimateParams.MIN_CLIMATE_VARIATION,
            ClimateParams.MAX_CLIMATE_VARIATION);
        builder.integer(
            climate,
            "config.worldclimatecontroller.biomeRegionSize",
            "config.worldclimatecontroller.biomeRegionSize.tooltip",
            () -> Config.biomeRegionSize,
            value -> Config.biomeRegionSize = value,
            1600,
            100,
            4000,
            100);
        MbConfigCategory tints = builder
            .category("tints", "config.worldclimatecontroller.category.tints", UiIcons.GRASS);
        builder.bool(
            tints,
            "config.worldclimatecontroller.biomeTintsEnabled",
            "config.worldclimatecontroller.biomeTintsEnabled.tooltip",
            () -> Config.biomeTintsEnabled,
            value -> Config.biomeTintsEnabled = value,
            true);
        MbConfigCategory diagnostics = builder
            .category("diagnostics", "config.worldclimatecontroller.category.diagnostics", UiIcons.WARNING);
        builder.bool(
            diagnostics,
            "config.worldclimatecontroller.debugLogging",
            "config.worldclimatecontroller.debugLogging.tooltip",
            () -> Config.debugLogging,
            value -> Config.debugLogging = value,
            false);
        builder.onSave(Config::save);
    }
}
