package com.marrybye.worldclimatecontroller.common.command;

import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;

import com.marrybye.worldclimatecontroller.api.PreviewDataProvider;
import com.marrybye.worldclimatecontroller.api.PreviewRegistry;
import com.marrybye.worldclimatecontroller.network.PacketOpenPreview;
import com.marrybye.worldclimatecontroller.network.WccNetwork;

/** Opens the interactive WCC world preview: {@code /wcc_preview [blockX blockZ]}. */
public class WccPreviewCommand extends CommandBase {

    @Override
    public String getCommandName() {
        return "wcc_preview";
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "/wcc_preview [blockX blockZ]";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 0;
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        if (!(sender instanceof EntityPlayerMP)) {
            sender.addChatMessage(new ChatComponentTranslation("wcc.command.player_only"));
            return;
        }
        EntityPlayerMP player = (EntityPlayerMP) sender;
        int blockX = (int) Math.floor(player.posX);
        int blockZ = (int) Math.floor(player.posZ);
        if (args.length >= 2) {
            blockX = CommandBase.parseInt(sender, args[0]);
            blockZ = CommandBase.parseInt(sender, args[1]);
        } else if (args.length == 1) {
            throw new WrongUsageException(getCommandUsage(sender));
        }
        World overworld = DimensionManager.getWorld(0);
        World world = overworld != null ? overworld : player.worldObj;
        long seed = world != null ? world.getSeed() : player.worldObj.getSeed();
        String worldType = "default";
        if (world != null && world.getWorldInfo() != null
            && world.getWorldInfo()
                .getTerrainType() != null) {
            worldType = world.getWorldInfo()
                .getTerrainType()
                .getWorldTypeName();
        }
        PreviewDataProvider provider = PreviewRegistry.providerForWorldType(worldType);
        String providerId = "";
        String context = "";
        if (provider != null) {
            providerId = provider.getId();
            try {
                String token = provider.createServerContext(world);
                if (token != null) {
                    context = token;
                }
            } catch (Throwable ignored) {}
        }
        int chunkX = blockX >> 4;
        int chunkZ = blockZ >> 4;
        boolean canTeleport = player.dimension == 0
            && (player.capabilities.isCreativeMode || player.canCommandSenderUseCommand(2, "tp"));
        WccNetwork.CHANNEL
            .sendTo(new PacketOpenPreview(seed, chunkX, chunkZ, canTeleport, providerId, context), player);
    }
}
