package com.marrybye.worldclimatecontroller.common.world;

import java.io.File;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldType;

import com.marrybye.worldclimatecontroller.Config;
import com.marrybye.worldclimatecontroller.WorldClimateController;
import com.marrybye.worldclimatecontroller.catalog.BiomeCatalog;
import com.marrybye.worldclimatecontroller.catalog.BiomeCatalogBuilder;
import com.marrybye.worldclimatecontroller.catalog.GeneratorMode;
import com.marrybye.worldclimatecontroller.common.gen.LayerBuilder;
import com.marrybye.worldclimatecontroller.core.ClimateParams;

/**
 * Reads save data before the first world object exists and arms the layer hook. This is necessary because
 * {@code World} constructs {@code WorldChunkManager} (and therefore the GenLayer stack) inside its constructor,
 * before {@code WorldEvent.Load} is fired, and new-world spawn creation can generate chunks during that constructor.
 */
public final class ServerWorldPreparation {

    private ServerWorldPreparation() {}

    public static void prepare(MinecraftServer server) {
        if (server == null) {
            return;
        }
        try {
            File worldDir = resolveWorldDirectory(server);
            File configDir = Config.getConfigDir();
            boolean existingWorld = isExistingWorld(worldDir);

            BiomeCatalog catalog;
            try {
                catalog = BiomeCatalogBuilder
                    .build(configDir, com.marrybye.worldclimatecontroller.compat.CompatBridges.collectDescriptors());
            } catch (Throwable throwable) {
                WorldClimateController.LOG
                    .error("Failed to build WCC biome catalog; continuing with an empty catalog", throwable);
                catalog = BiomeCatalog.empty();
            }

            GeneratorMode initialMode;
            String initialReason;
            ClimateParams params;
            int regionSize;
            boolean explicitWrap = false;
            boolean hasSavedData = false;

            if (existingWorld) {
                WccWorldData disk = WccWorldData.readFromFile(worldDir);
                if (disk != null) {
                    hasSavedData = true;
                    initialMode = disk.getMode();
                    initialReason = disk.getReason();
                    params = disk.getClimateParams();
                    regionSize = disk.getBiomeRegionSize();
                    explicitWrap = disk.isExplicitWrap();
                } else {
                    initialMode = GeneratorMode.PASSIVE;
                    initialReason = "existing-world-without-wcc-data";
                    params = new ClimateParams(ClimateParams.CURRENT_ALGORITHM_VERSION, Config.climateVariation);
                    regionSize = Config.biomeRegionSize;
                    explicitWrap = false;
                }
            } else {
                initialMode = GeneratorMode.WRAP;
                initialReason = "new-world";
                params = new ClimateParams(ClimateParams.CURRENT_ALGORITHM_VERSION, Config.climateVariation);
                regionSize = Config.biomeRegionSize;
            }

            // Headless harness baseline: force an untouched vanilla stack while still collecting audit metrics.
            if ("true".equalsIgnoreCase(System.getProperty("wcc.autotest.baseline"))) {
                initialMode = GeneratorMode.PASSIVE;
                initialReason = "autotest-vanilla-baseline";
                explicitWrap = false;
            }

            PreparedWorld plan = new PreparedWorld(
                Thread.currentThread(),
                worldDir,
                configDir,
                existingWorld,
                hasSavedData,
                catalog,
                params,
                regionSize,
                catalog.getHash(),
                explicitWrap,
                initialMode,
                initialReason);
            LayerBuilder.setPendingWorld(plan);
            WorldClimateController.LOG.info(
                "WCC prepared world: existing={}, savedData={}, plannedMode={}, reason={}, algorithm={}, variation={}, regionSize={}, catalogHash={}, catalogAccepted={}",
                existingWorld,
                hasSavedData,
                initialMode,
                initialReason,
                params.getAlgorithmVersion(),
                params.getClimateVariation(),
                regionSize,
                catalog.getHash(),
                catalog.getStats()
                    .getAccepted());
            if (catalog.getStats()
                .getWarnings() != null) {
                for (String warning : catalog.getStats()
                    .getWarnings()) {
                    WorldClimateController.LOG.warn("WCC catalog warning: {}", warning);
                }
            }
        } catch (Throwable throwable) {
            WorldClimateController.LOG
                .error("WCC server world preparation failed; world will use PASSIVE mode", throwable);
            try {
                PreparedWorld fallback = new PreparedWorld(
                    Thread.currentThread(),
                    null,
                    Config.getConfigDir(),
                    true,
                    false,
                    BiomeCatalog.empty(),
                    ClimateParams.defaults(),
                    Config.biomeRegionSize,
                    "",
                    false,
                    GeneratorMode.PASSIVE,
                    "preparation-failed");
                LayerBuilder.setPendingWorld(fallback);
            } catch (Throwable ignored) {}
        }
    }

    public static File resolveWorldDirectory(MinecraftServer server) {
        String folderName = server.getFolderName();
        if (folderName == null || folderName.isEmpty()) {
            return null;
        }
        File savesOrRoot;
        if (server.isDedicatedServer()) {
            savesOrRoot = server.getFile(folderName);
        } else {
            savesOrRoot = new File(server.getFile("saves"), folderName);
        }
        return savesOrRoot;
    }

    public static String worldTypeName(WorldType type) {
        return type == null ? "default" : type.getWorldTypeName();
    }

    /**
     * Distinguishes an existing played world from a brand-new save. Singleplayer creates and saves level.dat with
     * {@code initialized=false} before the integrated server starts, so mere file existence is not enough: a save is
     * existing when level.dat exists and either has no legacy {@code initialized} flag or has it set to true. Reading
     * failures are treated as existing (safe PASSIVE default).
     */
    public static boolean isExistingWorld(File worldDir) {
        if (worldDir == null) {
            return true;
        }
        File levelDat = new File(worldDir, "level.dat");
        if (!levelDat.isFile()) {
            return false;
        }
        java.io.FileInputStream stream = null;
        try {
            stream = new java.io.FileInputStream(levelDat);
            net.minecraft.nbt.NBTTagCompound root = net.minecraft.nbt.CompressedStreamTools.readCompressed(stream);
            if (root == null || !root.hasKey("Data", 10)) {
                return true;
            }
            net.minecraft.nbt.NBTTagCompound data = root.getCompoundTag("Data");
            if (!data.hasKey("initialized")) {
                return true;
            }
            return data.getBoolean("initialized");
        } catch (Throwable ignored) {
            return true;
        } finally {
            if (stream != null) {
                try {
                    stream.close();
                } catch (Throwable ignored) {}
            }
        }
    }
}
