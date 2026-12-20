package com.marrybye.worldclimatecontroller;

import com.marrybye.worldclimatecontroller.common.WccServerTasks;
import com.marrybye.worldclimatecontroller.common.autotest.AutotestProbe;
import com.marrybye.worldclimatecontroller.common.command.WccAuditCommand;
import com.marrybye.worldclimatecontroller.common.command.WccModeCommand;
import com.marrybye.worldclimatecontroller.common.command.WccPregenCommand;
import com.marrybye.worldclimatecontroller.common.command.WccPreviewCommand;
import com.marrybye.worldclimatecontroller.common.world.WccWorldEvents;
import com.marrybye.worldclimatecontroller.common.world.WorldSyncInfo;
import com.marrybye.worldclimatecontroller.network.WccNetwork;

import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPostInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;
import cpw.mods.fml.common.event.FMLServerStartingEvent;

public class CommonProxy {

    public void preInit(FMLPreInitializationEvent event) {
        WccNetwork.init();
        WccServerTasks.init();
        AutotestProbe.registerIfEnabled();
        net.minecraftforge.common.MinecraftForge.TERRAIN_GEN_BUS
            .register(new com.marrybye.worldclimatecontroller.common.gen.LayerBuilder());
        WccWorldEvents.register();
    }

    public void init(FMLInitializationEvent event) {}

    public void postInit(FMLPostInitializationEvent event) {}

    public void serverStarting(FMLServerStartingEvent event) {
        event.registerServerCommand(new WccPreviewCommand());
        event.registerServerCommand(new WccAuditCommand());
        event.registerServerCommand(new WccPregenCommand());
        event.registerServerCommand(new WccModeCommand());
    }

    /** Legacy 6-argument entry point kept for older callers; forwards with no synchronized world snapshot. */
    public void openPreview(long seed, int chunkX, int chunkZ, boolean canTeleport, String providerId, String context) {
        openPreview(seed, chunkX, chunkZ, canTeleport, providerId, context, null);
    }

    public void openPreview(long seed, int chunkX, int chunkZ, boolean canTeleport, String providerId, String context,
        WorldSyncInfo info) {}
}
