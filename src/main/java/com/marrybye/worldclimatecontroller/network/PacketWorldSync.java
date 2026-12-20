package com.marrybye.worldclimatecontroller.network;

import net.minecraft.client.Minecraft;

import com.marrybye.worldclimatecontroller.common.world.WorldRuntimeRegistry;
import com.marrybye.worldclimatecontroller.common.world.WorldSyncInfo;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/** Server-to-client world snapshot synchronization sent on login and used for client temperature/snow/preview. */
public final class PacketWorldSync implements IMessage {

    private WorldSyncInfo info;

    public PacketWorldSync() {}

    public PacketWorldSync(WorldSyncInfo info) {
        this.info = info;
    }

    public WorldSyncInfo getInfo() {
        return info;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.info = WorldSyncInfo.readFrom(buf);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        if (this.info == null) {
            new WorldSyncInfo(
                0L,
                "default",
                com.marrybye.worldclimatecontroller.catalog.GeneratorMode.PASSIVE,
                com.marrybye.worldclimatecontroller.core.ClimateParams.CURRENT_ALGORITHM_VERSION,
                com.marrybye.worldclimatecontroller.core.ClimateParams.DEFAULT_CLIMATE_VARIATION,
                1600,
                "",
                "no-data",
                false).writeTo(buf);
        } else {
            this.info.writeTo(buf);
        }
    }

    public static final class Handler implements IMessageHandler<PacketWorldSync, IMessage> {

        @Override
        public IMessage onMessage(final PacketWorldSync message, MessageContext ctx) {
            final Minecraft mc = Minecraft.getMinecraft();
            if (mc == null) {
                return null;
            }
            final WorldSyncInfo info = message.info;
            mc.func_152344_a(new Runnable() {

                @Override
                public void run() {
                    if (mc.theWorld != null) {
                        WorldRuntimeRegistry.applyClientSync(mc.theWorld, info);
                    }
                }
            });
            return null;
        }
    }
}
