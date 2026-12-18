package com.marrybye.worldclimatecontroller.client;

import com.marrybye.mbui.ui.UiIcon;
import com.marrybye.mbui.ui.UiIcons;

/** Visualization modes of the WCC preview map. */
enum PreviewMode {

    RELIEF("wcc.preview.mode.relief", UiIcons.TERRAIN),
    TEMPERATURE("wcc.preview.mode.temperature", UiIcons.THERMOSTAT),
    HEIGHT("wcc.preview.mode.height", UiIcons.LAYERS),
    BIOME("wcc.preview.mode.biome", UiIcons.ECO);

    final String labelKey;
    final UiIcon icon;

    PreviewMode(String labelKey, UiIcon icon) {
        this.labelKey = labelKey;
        this.icon = icon;
    }
}
