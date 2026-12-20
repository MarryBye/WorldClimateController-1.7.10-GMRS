package com.marrybye.worldclimatecontroller.common.command;

import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.world.World;
import net.minecraftforge.common.DimensionManager;

import com.marrybye.worldclimatecontroller.WorldClimateController;
import com.marrybye.worldclimatecontroller.catalog.GeneratorMode;
import com.marrybye.worldclimatecontroller.common.world.WccWorldData;
import com.marrybye.worldclimatecontroller.common.world.WccWorldRuntime;
import com.marrybye.worldclimatecontroller.common.world.WorldRuntimeRegistry;
import com.marrybye.worldclimatecontroller.common.world.WorldSyncInfo;

/**
 * Operator-only world mode management. {@code /wcc_mode} shows the effective mode and reason; {@code /wcc_mode wrap
 * confirm} / {@code /wcc_mode passive confirm} explicitly change the saved mode for an existing world, taking effect
 * after the world is reloaded (existing chunks keep their old biomes, so a seam is expected and warned about).
 */
public class WccModeCommand extends CommandBase {

    @Override
    public String getCommandName() {
        return "wcc_mode";
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "/wcc_mode [wrap confirm|passive confirm|status]";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 2;
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        World world = DimensionManager.getWorld(0);
        if (world == null) {
            sender.addChatMessage(new ChatComponentText(EnumChatFormatting.RED + "Overworld is not loaded."));
            return;
        }
        WccWorldRuntime runtime = WorldRuntimeRegistry.get(world);
        if (args.length == 0 || "status".equalsIgnoreCase(args[0])) {
            if (runtime == null) {
                sender.addChatMessage(new ChatComponentText(EnumChatFormatting.RED + "WCC runtime is not attached."));
                return;
            }
            WorldSyncInfo info = runtime.getSyncInfo();
            sender.addChatMessage(
                new ChatComponentText(
                    EnumChatFormatting.GOLD + "WCC mode: "
                        + info.getMode()
                            .name()
                        + " (reason="
                        + info.getReason()
                        + ", explicitWrap="
                        + info.isExplicitWrap()
                        + ")"));
            sender.addChatMessage(
                new ChatComponentText(
                    EnumChatFormatting.GRAY + "algorithmVersion="
                        + info.getAlgorithmVersion()
                        + ", climateVariation="
                        + info.getClimateVariation()
                        + ", biomeRegionSize="
                        + info.getBiomeRegionSize()
                        + ", worldType="
                        + info.getWorldTypeId()
                        + ", catalogHash="
                        + (info.getCatalogHash()
                            .isEmpty() ? "<none>" : info.getCatalogHash())));
            return;
        }
        String action = args[0].toLowerCase(java.util.Locale.ROOT);
        if (!"wrap".equals(action) && !"passive".equals(action)) {
            sender.addChatMessage(new ChatComponentText(EnumChatFormatting.RED + getCommandUsage(sender)));
            return;
        }
        if (args.length < 2 || !"confirm".equalsIgnoreCase(args[1])) {
            sender.addChatMessage(
                new ChatComponentText(
                    EnumChatFormatting.YELLOW + "This changes how NEW chunks generate and may create a visible seam at "
                        + "existing chunk borders (existing chunks keep their biomes). Re-run as /wcc_mode "
                        + action
                        + " confirm to apply after reload."));
            return;
        }
        WccWorldData data = WccWorldData.load(world);
        if (data == null) {
            data = WccWorldData.loadOrCreate(world);
        }
        if (data == null) {
            sender.addChatMessage(new ChatComponentText(EnumChatFormatting.RED + "Cannot access world WCC data."));
            return;
        }
        GeneratorMode newMode = "wrap".equals(action) ? GeneratorMode.WRAP : GeneratorMode.PASSIVE;
        GeneratorMode oldMode = runtime != null ? runtime.getMode() : data.getMode();
        if (oldMode == newMode && newMode == data.getMode()) {
            sender.addChatMessage(
                new ChatComponentText(EnumChatFormatting.YELLOW + "World is already in " + newMode.name() + " mode."));
            return;
        }
        data.setMode(newMode);
        data.setReason("explicit-command-" + action);
        data.setExplicitWrap(newMode == GeneratorMode.WRAP);
        data.markDirty();
        try {
            if (world.mapStorage != null) {
                world.mapStorage.saveAllData();
            }
        } catch (Throwable throwable) {
            WorldClimateController.LOG
                .warn("Could not flush WCC world data immediately; it will save with the world", throwable);
        }
        sender.addChatMessage(
            new ChatComponentText(
                EnumChatFormatting.GOLD + "WCC mode for this world saved as "
                    + newMode.name()
                    + ". Leave and reload the world for it to take effect; existing chunks keep their old biomes, so a "
                    + "seam at new chunk borders is expected."));
        WorldClimateController.LOG
            .info("WCC mode changed by command: {} -> {} (reason=explicit-command-{})", oldMode, newMode, action);
    }
}
