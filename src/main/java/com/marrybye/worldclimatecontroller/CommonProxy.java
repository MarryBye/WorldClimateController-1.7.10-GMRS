package com.marrybye.worldclimatecontroller;

import com.marrybye.worldclimatecontroller.common.WccServerTasks;
import com.marrybye.worldclimatecontroller.common.command.WccPreviewCommand;
import com.marrybye.worldclimatecontroller.network.WccNetwork;

import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStartingEvent;

public class CommonProxy {

    public void preInit(FMLPreInitializationEvent event) {
        WccNetwork.init();
        WccServerTasks.init();
    }

    public void init(FMLInitializationEvent event) {}

    public void postInit(FMLPostInitializationEvent event) {}

    public void serverStarting(FMLServerStartingEvent event) {
        event.registerServerCommand(new WccPreviewCommand());
    }

    public void openPreview(long seed, int chunkX, int chunkZ, boolean canTeleport, String providerId,
        String context) {}
}
