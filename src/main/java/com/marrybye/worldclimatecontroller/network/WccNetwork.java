package com.marrybye.worldclimatecontroller.network;

import net.minecraft.entity.player.EntityPlayerMP;

import com.marrybye.worldclimatecontroller.common.world.WorldSyncInfo;

import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;

public final class WccNetwork {

    // FML prevalidation limits channel identifiers to 20 characters; the mod id is longer.
    public static final SimpleNetworkWrapper CHANNEL = NetworkRegistry.INSTANCE.newSimpleChannel("wcc_climate");

    private static boolean initialized;

    private WccNetwork() {}

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        CHANNEL.registerMessage(PacketOpenPreview.Handler.class, PacketOpenPreview.class, 0, Side.CLIENT);
        CHANNEL.registerMessage(PacketClimateTeleport.Handler.class, PacketClimateTeleport.class, 1, Side.SERVER);
        CHANNEL.registerMessage(PacketWorldSync.Handler.class, PacketWorldSync.class, 2, Side.CLIENT);
    }

    public static void sendWorldSync(EntityPlayerMP player, WorldSyncInfo info) {
        if (player == null || info == null) {
            return;
        }
        CHANNEL.sendTo(new PacketWorldSync(info), player);
    }
}
