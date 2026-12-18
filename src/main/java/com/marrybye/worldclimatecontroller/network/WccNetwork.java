package com.marrybye.worldclimatecontroller.network;

import com.marrybye.worldclimatecontroller.WorldClimateController;

import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;

public final class WccNetwork {

    public static final SimpleNetworkWrapper CHANNEL = NetworkRegistry.INSTANCE
        .newSimpleChannel(WorldClimateController.MODID);

    private static boolean initialized;

    private WccNetwork() {}

    public static void init() {
        if (initialized) {
            return;
        }
        initialized = true;
        CHANNEL.registerMessage(PacketOpenClimateMap.Handler.class, PacketOpenClimateMap.class, 0, Side.CLIENT);
        CHANNEL.registerMessage(PacketClimateTeleport.Handler.class, PacketClimateTeleport.class, 1, Side.SERVER);
    }
}
