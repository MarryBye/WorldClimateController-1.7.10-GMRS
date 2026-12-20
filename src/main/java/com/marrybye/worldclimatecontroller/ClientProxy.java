package com.marrybye.worldclimatecontroller;

import net.minecraft.client.Minecraft;

import com.marrybye.mbui.api.MbUiRegistry;
import com.marrybye.worldclimatecontroller.client.ClimateConfigProvider;
import com.marrybye.worldclimatecontroller.client.GuiWccPreview;
import com.marrybye.worldclimatecontroller.common.world.WorldSyncInfo;

import cpw.mods.fml.common.event.FMLPreInitializationEvent;

public class ClientProxy extends CommonProxy {

    @Override
    public void preInit(FMLPreInitializationEvent event) {
        super.preInit(event);
        MbUiRegistry.register(new ClimateConfigProvider());
    }

    @Override
    public void openPreview(final long seed, final int chunkX, final int chunkZ, final boolean canTeleport,
        final String providerId, final String context) {
        openPreview(seed, chunkX, chunkZ, canTeleport, providerId, context, null);
    }

    @Override
    public void openPreview(final long seed, final int chunkX, final int chunkZ, final boolean canTeleport,
        final String providerId, final String context, final WorldSyncInfo info) {
        final Minecraft mc = Minecraft.getMinecraft();
        if (mc == null) {
            return;
        }
        mc.func_152344_a(new Runnable() {

            @Override
            public void run() {
                mc.displayGuiScreen(new GuiWccPreview(seed, chunkX, chunkZ, canTeleport, providerId, context, info));
            }
        });
    }
}
