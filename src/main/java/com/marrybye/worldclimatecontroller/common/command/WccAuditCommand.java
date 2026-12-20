package com.marrybye.worldclimatecontroller.common.command;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.Charset;
import java.util.List;

import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.world.World;
import net.minecraft.world.WorldType;
import net.minecraftforge.common.DimensionManager;

import com.marrybye.worldclimatecontroller.WorldClimateController;
import com.marrybye.worldclimatecontroller.common.audit.AuditReport;
import com.marrybye.worldclimatecontroller.common.audit.AuditRunner;
import com.marrybye.worldclimatecontroller.common.world.WccWorldRuntime;
import com.marrybye.worldclimatecontroller.common.world.WorldRuntimeRegistry;
import com.marrybye.worldclimatecontroller.common.world.WorldSyncInfo;

/**
 * Operator-only numerical compatibility audit: {@code /wcc_audit [areaChunks] [file]}. Samples the real raw and WCC
 * GenLayer stacks over an area (default 20x20 chunks) without generating chunks and reports catalog, role safety,
 * terrain-class border and selection statistics. When {@code file} is given the same report lines are also written to
 * that path (relative to the server working directory unless absolute).
 */
public class WccAuditCommand extends CommandBase {

    @Override
    public String getCommandName() {
        return "wcc_audit";
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "/wcc_audit [areaChunks] [file]";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 2;
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        int areaChunks = AuditRunner.DEFAULT_AREA_CHUNKS;
        if (args.length >= 1) {
            areaChunks = CommandBase.parseInt(sender, args[0]);
        }
        areaChunks = Math.max(4, Math.min(64, areaChunks));
        World world = DimensionManager.getWorld(0);
        if (world == null) {
            sender.addChatMessage(
                new ChatComponentText(
                    EnumChatFormatting.RED + "Overworld is not loaded; /wcc_audit requires a loaded world."));
            return;
        }
        WccWorldRuntime runtime = WorldRuntimeRegistry.get(world);
        if (runtime == null) {
            sender.addChatMessage(
                new ChatComponentText(EnumChatFormatting.RED + "WCC runtime is not attached to this world."));
            return;
        }
        WorldSyncInfo info = runtime.getSyncInfo();
        try {
            WorldType type = WorldType.parseWorldType(info.getWorldTypeId());
            if (type == null) {
                type = world.getWorldInfo() != null ? world.getWorldInfo()
                    .getTerrainType() : WorldType.DEFAULT;
            }
            int centerX = 0;
            int centerZ = 0;
            try {
                if (world.getWorldInfo() != null) {
                    centerX = world.getWorldInfo()
                        .getSpawnX();
                    centerZ = world.getWorldInfo()
                        .getSpawnZ();
                }
            } catch (Throwable ignored) {}
            AuditReport report = AuditRunner.run(
                info.getSeed(),
                type,
                info.getWorldTypeId(),
                info.getMode(),
                info.getClimateParams(),
                info.getBiomeRegionSize(),
                runtime.getCatalog(),
                areaChunks,
                centerX,
                centerZ);
            List<String> lines = report.formatLines();
            for (String line : lines) {
                sender.addChatMessage(new ChatComponentText(EnumChatFormatting.GRAY + line));
                WorldClimateController.LOG.info("[wcc_audit] {}", line);
            }
            if (args.length >= 2 && args[1] != null
                && !args[1].trim()
                    .isEmpty()) {
                File target = new File(args[1].trim());
                try {
                    writeReport(target, lines);
                    sender.addChatMessage(
                        new ChatComponentText(
                            EnumChatFormatting.GRAY + "WCC audit report written to " + target.getPath()));
                    WorldClimateController.LOG.info("WCC audit report written to {}", target.getPath());
                } catch (Throwable throwable) {
                    WorldClimateController.LOG.warn("WCC audit could not write report file {}", target, throwable);
                    sender.addChatMessage(
                        new ChatComponentText(
                            EnumChatFormatting.RED + "WCC audit could not write file: "
                                + throwable.getClass()
                                    .getSimpleName()));
                }
            }
        } catch (Throwable throwable) {
            WorldClimateController.LOG.error("WCC audit failed", throwable);
            sender.addChatMessage(
                new ChatComponentText(
                    EnumChatFormatting.RED + "WCC audit failed: "
                        + throwable.getClass()
                            .getSimpleName()));
            if (com.marrybye.worldclimatecontroller.Config.debugLogging) {
                for (StackTraceElement element : throwable.getStackTrace()) {
                    sender.addChatMessage(
                        new ChatComponentText(EnumChatFormatting.DARK_GRAY + "  at " + element.toString()));
                }
            }
        }
    }

    private static void writeReport(File target, List<String> lines) throws Exception {
        File parent = target.getAbsoluteFile()
            .getParentFile();
        if (parent != null && !parent.isDirectory()) {
            parent.mkdirs();
        }
        StringBuilder content = new StringBuilder();
        for (String line : lines) {
            content.append(line)
                .append('\n');
        }
        FileOutputStream stream = new FileOutputStream(target);
        OutputStreamWriter writer = new OutputStreamWriter(stream, Charset.forName("UTF-8"));
        try {
            writer.write(content.toString());
            writer.flush();
        } finally {
            writer.close();
            stream.close();
        }
    }
}
