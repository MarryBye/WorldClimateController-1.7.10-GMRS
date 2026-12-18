package com.marrybye.worldclimatecontroller.client;

import com.marrybye.mbui.client.MbUiFactory;
import com.marrybye.worldclimatecontroller.WorldClimateController;

public class ClimateConfigScreenFactory extends MbUiFactory {

    public ClimateConfigScreenFactory() {
        super(WorldClimateController.MODID, ClimateConfigScreen.class);
    }
}
