package com.marrybye.worldclimatecontroller;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.marrybye.worldclimatecontroller.common.ImcHandler;
import com.marrybye.worldclimatecontroller.common.WccServerTasks;
import com.marrybye.worldclimatecontroller.common.world.ServerWorldPreparation;
import com.marrybye.worldclimatecontroller.common.world.WccWorldEvents;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLInterModComms;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLServerAboutToStartEvent;
import cpw.mods.fml.common.event.FMLServerStartingEvent;
import cpw.mods.fml.common.event.FMLServerStoppingEvent;

@Mod(
    modid = WorldClimateController.MODID,
    name = WorldClimateController.NAME,
    version = Tags.VERSION,
    guiFactory = "com.marrybye.worldclimatecontroller.client.ClimateConfigScreenFactory",
    acceptedMinecraftVersions = "[1.7.10]",
    acceptableRemoteVersions = "*",
    dependencies = "required-after:gtnhlib@[0.12.17,);required-after:unimixins;required-after:hodgepodge@[2.8.23,);"
        + "required-after:lwjgl3ify@[3.1.1,);required-after:mbui;after:angelica")
public class WorldClimateController {

    public static final String MODID = "worldclimatecontroller";
    public static final String NAME = "World Climate Controller";
    public static final Logger LOG = LogManager.getLogger(MODID);

    @SidedProxy(
        clientSide = "com.marrybye.worldclimatecontroller.ClientProxy",
        serverSide = "com.marrybye.worldclimatecontroller.CommonProxy")
    public static CommonProxy proxy;

    private static boolean initialized;

    public static boolean isInitialized() {
        return initialized;
    }

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        Config.synchronizeConfiguration(event.getSuggestedConfigurationFile());
        initialized = true;
        proxy.preInit(event);
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        proxy.init(event);
    }

    @Mod.EventHandler
    public void postInit(FMLPostInitializationEvent event) {
        proxy.postInit(event);
    }

    @Mod.EventHandler
    public void processIMC(FMLInterModComms.IMCEvent event) {
        ImcHandler.process(event);
    }

    @Mod.EventHandler
    public void serverAboutToStart(FMLServerAboutToStartEvent event) {
        ServerWorldPreparation.prepare(event.getServer());
    }

    @Mod.EventHandler
    public void serverStarting(FMLServerStartingEvent event) {
        proxy.serverStarting(event);
    }

    @Mod.EventHandler
    public void serverStopping(FMLServerStoppingEvent event) {
        WccWorldEvents.onServerStopping();
        WccServerTasks.clear();
    }
}
