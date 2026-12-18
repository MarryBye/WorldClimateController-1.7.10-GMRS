package com.marrybye.worldclimatecontroller.common.command;

import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;

import com.marrybye.worldclimatecontroller.network.PacketOpenClimateMap;
import com.marrybye.worldclimatecontroller.network.WccNetwork;

/** Opens the interactive WCC temperature map: {@code /wcc_climate [blockX blockZ]}. */
public class WccClimateCommand extends CommandBase {

    @Override
    public String getCommandName() {
        return "wcc_climate";
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "/wcc_climate [blockX blockZ]";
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
            throw new net.minecraft.command.WrongUsageException(getCommandUsage(sender));
        }
        World overworld = DimensionManager.getWorld(0);
        long seed = overworld != null ? overworld.getSeed() : player.worldObj.getSeed();
        int chunkX = blockX >> 4;
        int chunkZ = blockZ >> 4;
        boolean canTeleport = player.dimension == 0
            && (player.capabilities.isCreativeMode || player.canCommandSenderUseCommand(2, "tp"));
        WccNetwork.CHANNEL.sendTo(new PacketOpenClimateMap(seed, chunkX, chunkZ, canTeleport), player);
    }
}
