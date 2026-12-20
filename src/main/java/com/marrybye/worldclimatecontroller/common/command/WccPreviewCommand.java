package com.marrybye.worldclimatecontroller.common.command;

import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;
import net.minecraft.world.WorldType;
import net.minecraftforge.common.DimensionManager;

import com.marrybye.worldclimatecontroller.Config;
import com.marrybye.worldclimatecontroller.api.PreviewDataProvider;
import com.marrybye.worldclimatecontroller.api.PreviewRegistry;
import com.marrybye.worldclimatecontroller.catalog.GeneratorMode;
import com.marrybye.worldclimatecontroller.common.world.WccWorldRuntime;
import com.marrybye.worldclimatecontroller.common.world.WorldRuntimeRegistry;
import com.marrybye.worldclimatecontroller.common.world.WorldSyncInfo;
import com.marrybye.worldclimatecontroller.core.ClimateParams;
import com.marrybye.worldclimatecontroller.network.PacketOpenPreview;
import com.marrybye.worldclimatecontroller.network.WccNetwork;

/**
 * Operator-only interactive WCC preview: {@code /wcc_preview [blockX blockZ]}. Requires permission level 2 so the
 * world seed is never disclosed to non-operators in multiplayer.
 */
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
        return 2;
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
        World world = DimensionManager.getWorld(0);
        if (world == null) {
            world = player.worldObj;
        }
        if (world == null) {
            sender.addChatMessage(new ChatComponentTranslation("wcc.command.no_world"));
            return;
        }
        long seed = world.getSeed();
        WorldType terrainType = world.getWorldInfo() != null ? world.getWorldInfo()
            .getTerrainType() : WorldType.DEFAULT;
        String worldType = terrainType == null ? "default" : terrainType.getWorldTypeName();
        WccWorldRuntime runtime = WorldRuntimeRegistry.get(world);
        WorldSyncInfo info;
        if (runtime != null) {
            info = runtime.getSyncInfo();
        } else {
            info = new WorldSyncInfo(
                seed,
                worldType,
                GeneratorMode.PASSIVE,
                ClimateParams.CURRENT_ALGORITHM_VERSION,
                ClimateParams.clampVariation(Config.climateVariation),
                Math.max(100, Math.min(4000, Config.biomeRegionSize)),
                "",
                "no-runtime",
                false);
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
            .sendTo(new PacketOpenPreview(seed, chunkX, chunkZ, canTeleport, providerId, context, info), player);
    }
}
