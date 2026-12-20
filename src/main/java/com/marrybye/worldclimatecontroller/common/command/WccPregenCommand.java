package com.marrybye.worldclimatecontroller.common.command;

import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;

import com.marrybye.worldclimatecontroller.WorldClimateController;
import com.marrybye.worldclimatecontroller.common.autotest.AutotestProbe;

/**
 * Operator-only manual debug pre-generator: {@code /wcc_pregen [radiusChunks]} forces generation of the chunk square
 * around overworld spawn using the same chunk loading logic as the headless autotest probe. Default radius is 2 chunks,
 * clamped to 0..16.
 */
public class WccPregenCommand extends CommandBase {

    @Override
    public String getCommandName() {
        return "wcc_pregen";
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "/wcc_pregen [radiusChunks]";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 2;
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        int radius = 2;
        if (args != null && args.length >= 1) {
            radius = CommandBase.parseInt(sender, args[0]);
        }
        radius = Math.max(0, Math.min(16, radius));
        WorldServer world = DimensionManager.getWorld(0);
        if (world == null) {
            sender.addChatMessage(
                new ChatComponentText(EnumChatFormatting.RED + "/wcc_pregen requires a loaded overworld."));
            return;
        }
        try {
            long start = System.currentTimeMillis();
            String summary = AutotestProbe.forcePregen(world, radius);
            long elapsed = System.currentTimeMillis() - start;
            String line = "WCC pregen finished: " + summary + ", wall_ms=" + elapsed;
            WorldClimateController.LOG.info("[wcc_pregen] {}", line);
            sender.addChatMessage(new ChatComponentText(EnumChatFormatting.GRAY + line));
        } catch (Throwable throwable) {
            WorldClimateController.LOG.error("WCC pregen failed", throwable);
            sender.addChatMessage(
                new ChatComponentText(
                    EnumChatFormatting.RED + "WCC pregen failed: "
                        + throwable.getClass()
                            .getSimpleName()));
        }
    }
}
