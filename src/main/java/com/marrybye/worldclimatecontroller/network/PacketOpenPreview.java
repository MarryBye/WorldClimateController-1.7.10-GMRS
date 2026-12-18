package com.marrybye.worldclimatecontroller.network;

import com.marrybye.worldclimatecontroller.WorldClimateController;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/** Server-to-client packet instructing the client to open the WCC preview screen. */
public class PacketOpenPreview implements IMessage {

    public long seed;
    public int chunkX;
    public int chunkZ;
    public boolean canTeleport;
    public String providerId = "";
    public String context = "";

    public PacketOpenPreview() {}

    public PacketOpenPreview(long seed, int chunkX, int chunkZ, boolean canTeleport, String providerId,
        String context) {
        this.seed = seed;
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
        this.canTeleport = canTeleport;
        this.providerId = providerId == null ? "" : providerId;
        this.context = context == null ? "" : context;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        seed = buf.readLong();
        chunkX = buf.readInt();
        chunkZ = buf.readInt();
        canTeleport = buf.readBoolean();
        providerId = ByteBufUtils.readUTF8String(buf);
        context = ByteBufUtils.readUTF8String(buf);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeLong(seed);
        buf.writeInt(chunkX);
        buf.writeInt(chunkZ);
        buf.writeBoolean(canTeleport);
        ByteBufUtils.writeUTF8String(buf, providerId == null ? "" : providerId);
        ByteBufUtils.writeUTF8String(buf, context == null ? "" : context);
    }

    public static class Handler implements IMessageHandler<PacketOpenPreview, IMessage> {

        @Override
        public IMessage onMessage(PacketOpenPreview message, MessageContext ctx) {
            WorldClimateController.proxy.openPreview(
                message.seed,
                message.chunkX,
                message.chunkZ,
                message.canTeleport,
                message.providerId,
                message.context);
            return null;
        }
    }
}
