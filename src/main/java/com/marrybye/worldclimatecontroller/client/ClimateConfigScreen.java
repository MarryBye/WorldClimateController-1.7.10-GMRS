package com.marrybye.worldclimatecontroller.client;

import net.minecraft.client.gui.GuiScreen;

import com.marrybye.mbui.client.MbConfigScreen;
import com.marrybye.worldclimatecontroller.WorldClimateController;

public class ClimateConfigScreen extends MbConfigScreen {

    public ClimateConfigScreen(GuiScreen parent) {
        super(parent, WorldClimateController.MODID);
    }
}
