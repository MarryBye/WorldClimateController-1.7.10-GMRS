package com.marrybye.worldclimatecontroller;

import net.minecraft.client.Minecraft;

import com.marrybye.mbui.api.MbUiRegistry;
import com.marrybye.worldclimatecontroller.client.ClimateConfigProvider;
import com.marrybye.worldclimatecontroller.client.GuiClimateMap;

import cpw.mods.fml.common.event.FMLPreInitializationEvent;

public class ClientProxy extends CommonProxy {

    @Override
    public void preInit(FMLPreInitializationEvent event) {
        super.preInit(event);
        MbUiRegistry.register(new ClimateConfigProvider());
    }

    @Override
    public void openClimateMap(long seed, int chunkX, int chunkZ, boolean canTeleport) {
        Minecraft.getMinecraft()
            .displayGuiScreen(new GuiClimateMap(seed, chunkX, chunkZ, canTeleport));
    }
}
