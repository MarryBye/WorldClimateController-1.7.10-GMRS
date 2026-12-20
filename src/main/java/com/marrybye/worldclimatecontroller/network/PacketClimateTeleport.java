package com.marrybye.worldclimatecontroller.network;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.WorldServer;

import com.marrybye.worldclimatecontroller.common.WccServerTasks;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/** Client-to-server packet requesting teleportation to a coordinate selected on the WCC preview map (op-only). */
public final class PacketClimateTeleport implements IMessage {

    private int targetX;
    private int targetZ;

    public PacketClimateTeleport() {}

    public PacketClimateTeleport(int targetX, int targetZ) {
        this.targetX = targetX;
        this.targetZ = targetZ;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        this.targetX = buf.readInt();
        this.targetZ = buf.readInt();
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(this.targetX);
        buf.writeInt(this.targetZ);
    }

    public static final class Handler implements IMessageHandler<PacketClimateTeleport, IMessage> {

        @Override
        public IMessage onMessage(PacketClimateTeleport message, MessageContext ctx) {
            if (ctx.getServerHandler() == null || ctx.getServerHandler().playerEntity == null) {
                return null;
            }
            final EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            final int x = clamp(message.targetX);
            final int z = clamp(message.targetZ);
            WccServerTasks.schedule(new Runnable() {

                @Override
                public void run() {
                    teleport(player, x, z);
                }
            });
            return null;
        }

        private static int clamp(int value) {
            return Math.max(-29000000, Math.min(29000000, value));
        }

        private static void teleport(EntityPlayerMP player, int x, int z) {
            if (player.playerNetServerHandler == null || player.worldObj == null || player.dimension != 0) {
                return;
            }
            if (!player.capabilities.isCreativeMode && !player.canCommandSenderUseCommand(2, "tp")) {
                player.addChatMessage(new ChatComponentTranslation("wcc.preview.tp.denied"));
                return;
            }
            WorldServer world = player.getServerForPlayer();
            int cx = x >> 4;
            int cz = z >> 4;
            boolean previousFinding = world.findingSpawnPoint;
            world.findingSpawnPoint = true;
            int topY;
            try {
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        world.theChunkProviderServer.loadChunk(cx + dx, cz + dz);
                    }
                }
                topY = world.getTopSolidOrLiquidBlock(x, z);
            } finally {
                world.findingSpawnPoint = previousFinding;
            }
            int safeY = Math.max(2, Math.min(250, topY + 2));
            player.mountEntity(null);
            player.fallDistance = 0.0F;
            player.setPositionAndUpdate(x + 0.5D, safeY, z + 0.5D);
            world.getPlayerManager()
                .updatePlayerPertinentChunks(player);
            player.addChatMessage(new ChatComponentTranslation("wcc.preview.tp.done", x, safeY, z));
        }
    }
}
