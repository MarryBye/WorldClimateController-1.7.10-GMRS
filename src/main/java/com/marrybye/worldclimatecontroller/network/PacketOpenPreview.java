package com.marrybye.worldclimatecontroller.network;

import com.marrybye.worldclimatecontroller.WorldClimateController;
import com.marrybye.worldclimatecontroller.common.world.WorldSyncInfo;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/** Server-to-client packet instructing the client to open the WCC preview screen (operator-only on the server). */
public final class PacketOpenPreview implements IMessage {

    private long seed;
    private int chunkX;
    private int chunkZ;
    private boolean canTeleport;
    private String providerId = "";
    private String context = "";
    private WorldSyncInfo worldInfo;

    public PacketOpenPreview() {}

    public PacketOpenPreview(long seed, int chunkX, int chunkZ, boolean canTeleport, String providerId, String context,
        WorldSyncInfo worldInfo) {
        this.seed = seed;
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
        this.canTeleport = canTeleport;
        this.providerId = providerId == null ? "" : providerId;
        this.context = context == null ? "" : context;
        this.worldInfo = worldInfo;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        seed = buf.readLong();
        chunkX = buf.readInt();
        chunkZ = buf.readInt();
        canTeleport = buf.readBoolean();
        providerId = ByteBufUtils.readUTF8String(buf);
        context = ByteBufUtils.readUTF8String(buf);
        worldInfo = WorldSyncInfo.readFrom(buf);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeLong(seed);
        buf.writeInt(chunkX);
        buf.writeInt(chunkZ);
        buf.writeBoolean(canTeleport);
        ByteBufUtils.writeUTF8String(buf, providerId == null ? "" : providerId);
        ByteBufUtils.writeUTF8String(buf, context == null ? "" : context);
        if (worldInfo == null) {
            new WorldSyncInfo(
                seed,
                "default",
                com.marrybye.worldclimatecontroller.catalog.GeneratorMode.PASSIVE,
                com.marrybye.worldclimatecontroller.core.ClimateParams.CURRENT_ALGORITHM_VERSION,
                com.marrybye.worldclimatecontroller.core.ClimateParams.DEFAULT_CLIMATE_VARIATION,
                1600,
                "",
                "preview-no-data",
                false).writeTo(buf);
        } else {
            worldInfo.writeTo(buf);
        }
    }

    public static final class Handler implements IMessageHandler<PacketOpenPreview, IMessage> {

        @Override
        public IMessage onMessage(PacketOpenPreview message, MessageContext ctx) {
            WorldClimateController.proxy.openPreview(
                message.seed,
                message.chunkX,
                message.chunkZ,
                message.canTeleport,
                message.providerId,
                message.context,
                message.worldInfo);
            return null;
        }
    }
}
