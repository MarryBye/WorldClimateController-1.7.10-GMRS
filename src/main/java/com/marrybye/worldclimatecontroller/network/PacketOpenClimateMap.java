package com.marrybye.worldclimatecontroller.network;

import com.marrybye.worldclimatecontroller.WorldClimateController;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/** Server-to-client packet instructing the client to open the WCC climate map. */
public class PacketOpenClimateMap implements IMessage {

    public long seed;
    public int chunkX;
    public int chunkZ;

    public PacketOpenClimateMap() {}

    public PacketOpenClimateMap(long seed, int chunkX, int chunkZ) {
        this.seed = seed;
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        seed = buf.readLong();
        chunkX = buf.readInt();
        chunkZ = buf.readInt();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeLong(seed);
        buf.writeInt(chunkX);
        buf.writeInt(chunkZ);
    }

    public static class Handler implements IMessageHandler<PacketOpenClimateMap, IMessage> {

        @Override
        public IMessage onMessage(PacketOpenClimateMap message, MessageContext ctx) {
            WorldClimateController.proxy.openClimateMap(message.seed, message.chunkX, message.chunkZ);
            return null;
        }
    }
}
