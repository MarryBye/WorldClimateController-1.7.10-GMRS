package com.marrybye.worldclimatecontroller.common.world;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.world.World;
import net.minecraft.world.WorldType;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.WorldEvent;

import com.marrybye.worldclimatecontroller.Config;
import com.marrybye.worldclimatecontroller.WorldClimateController;
import com.marrybye.worldclimatecontroller.catalog.BiomeCatalog;
import com.marrybye.worldclimatecontroller.catalog.BiomeDescriptor;
import com.marrybye.worldclimatecontroller.catalog.BiomeRole;
import com.marrybye.worldclimatecontroller.catalog.ForeignOwnerTracker;
import com.marrybye.worldclimatecontroller.catalog.GeneratorAdapter;
import com.marrybye.worldclimatecontroller.catalog.GeneratorAdapters;
import com.marrybye.worldclimatecontroller.catalog.GeneratorMode;
import com.marrybye.worldclimatecontroller.common.UnknownBiomeReporter;
import com.marrybye.worldclimatecontroller.common.gen.LayerBuilder;
import com.marrybye.worldclimatecontroller.core.ClimateParams;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;

/**
 * World/mode lifecycle: creates or loads per-world data, validates the effective mode against the injected layer and
 * generator support, attaches runtimes, handles WCC-friendly spawn biome lists in WRAP mode and synchronizes the world
 * snapshot to joining players.
 */
public final class WccWorldEvents {

    public static final String REASON_EXISTING_WORLD = "existing-world-without-wcc-data";

    @SubscribeEvent
    public void onWorldLoad(WorldEvent.Load event) {
        World world = event != null ? event.world : null;
        if (world == null || world.provider == null) {
            return;
        }
        if (world.isRemote) {
            WorldRuntimeRegistry.onClientWorldLoad(world);
            return;
        }
        if (world.provider.dimensionId != 0) {
            return;
        }
        try {
            handleServerOverworldLoad(world);
        } catch (Throwable throwable) {
            WorldClimateController.LOG.error("WCC world load handling failed; using PASSIVE fallback", throwable);
            try {
                WorldType type = world.getWorldInfo() != null ? world.getWorldInfo()
                    .getTerrainType() : WorldType.DEFAULT;
                WorldSyncInfo info = new WorldSyncInfo(
                    world.getSeed(),
                    ServerWorldPreparation.worldTypeName(type),
                    GeneratorMode.PASSIVE,
                    ClimateParams.CURRENT_ALGORITHM_VERSION,
                    ClimateParams.clampVariation(Config.climateVariation),
                    Config.biomeRegionSize,
                    "",
                    "load-error",
                    false);
                BiomeCatalog catalog = RuntimeFactory.buildCatalog(Config.getConfigDir());
                GeneratorAdapter adapter = GeneratorAdapters.select(type, world.getSeed());
                WccWorldRuntime runtime = RuntimeFactory.create(info, catalog, adapter, null);
                WorldRuntimeRegistry.attach(world, runtime);
            } catch (Throwable ignored) {}
            LayerBuilder.clearPendingWorld();
        }
    }

    private void handleServerOverworldLoad(World world) {
        PreparedWorld plan = LayerBuilder.getPendingWorld();
        long seed = world.getSeed();
        WorldType type = world.getWorldInfo() != null ? world.getWorldInfo()
            .getTerrainType() : WorldType.DEFAULT;
        String worldTypeName = ServerWorldPreparation.worldTypeName(type);
        BiomeCatalog catalog = plan != null && plan.catalog != null ? plan.catalog
            : RuntimeFactory.buildCatalog(Config.getConfigDir());
        GeneratorAdapter adapter = GeneratorAdapters.select(type, seed);

        WccWorldData data = WccWorldData.load(world);
        boolean createdNewData = false;
        WorldSyncInfo info;
        if (data == null) {
            createdNewData = true;
            GeneratorMode mode = plan != null ? plan.effectiveMode : GeneratorMode.PASSIVE;
            String reason = plan != null ? plan.effectiveReason : "no-server-preparation";
            ClimateParams params = plan != null ? plan.params
                : new ClimateParams(ClimateParams.CURRENT_ALGORITHM_VERSION, Config.climateVariation);
            int regionSize = plan != null ? plan.biomeRegionSize : Config.biomeRegionSize;
            boolean explicitWrap = plan != null && plan.explicitWrap;
            if (mode == GeneratorMode.WRAP) {
                if (plan == null || !plan.layerInjected || plan.effectiveMode != GeneratorMode.WRAP) {
                    mode = GeneratorMode.PASSIVE;
                    reason = plan != null && !plan.layerInjected && plan.effectiveMode == GeneratorMode.PASSIVE
                        ? plan.effectiveReason
                        : "layer-not-injected";
                } else if (adapter == null) {
                    mode = GeneratorMode.PASSIVE;
                    reason = "unsupported-world-type";
                } else if (Boolean.FALSE.equals(LayerBuilder.containsWccBaseLayer(world.getWorldChunkManager()))) {
                    mode = GeneratorMode.PASSIVE;
                    reason = "foreign-biome-source-after-init";
                }
            } else if (mode == GeneratorMode.NATIVE
                && (adapter == null || adapter.preferredMode() != GeneratorMode.NATIVE)) {
                    mode = GeneratorMode.PASSIVE;
                    reason = "native-adapter-missing";
                }
            String hash = catalog != null ? catalog.getHash() : "";
            info = new WorldSyncInfo(
                seed,
                worldTypeName,
                mode,
                params.getAlgorithmVersion(),
                params.getClimateVariation(),
                regionSize,
                hash,
                reason,
                explicitWrap);
            WorldClimateController.LOG.info(
                "WCC world data created: mode={}, reason={}, algorithm={}, variation={}, regionSize={}, catalogHash={}, existing={}",
                mode,
                reason,
                params.getAlgorithmVersion(),
                params.getClimateVariation(),
                regionSize,
                hash,
                plan != null && plan.existingWorld);
        } else {
            GeneratorMode mode = data.getMode();
            String reason = data.getReason();
            if (mode == GeneratorMode.WRAP) {
                if (plan == null || !plan.layerInjected || plan.effectiveMode != GeneratorMode.WRAP) {
                    String downgradeReason = plan != null && plan.effectiveMode == GeneratorMode.PASSIVE
                        && plan.effectiveReason != null
                        && !"new-world".equals(plan.initialReason) ? plan.effectiveReason : "layer-not-injected";
                    mode = GeneratorMode.PASSIVE;
                    reason = downgradeReason;
                } else if (adapter == null) {
                    mode = GeneratorMode.PASSIVE;
                    reason = "unsupported-world-type";
                } else if (Boolean.FALSE.equals(LayerBuilder.containsWccBaseLayer(world.getWorldChunkManager()))) {
                    mode = GeneratorMode.PASSIVE;
                    reason = "foreign-biome-source-after-init";
                }
            } else if (mode == GeneratorMode.NATIVE
                && (adapter == null || adapter.preferredMode() != GeneratorMode.NATIVE)) {
                    mode = GeneratorMode.PASSIVE;
                    reason = "native-adapter-missing";
                }
            if (mode != data.getMode()) {
                WorldClimateController.LOG
                    .warn("WCC downgraded saved world mode {} to PASSIVE: {}", data.getMode(), reason);
                data.setMode(mode);
                data.setReason(reason);
                data.markDirty();
            }
            info = new WorldSyncInfo(
                seed,
                worldTypeName,
                mode,
                data.getAlgorithmVersion(),
                data.getClimateVariation(),
                data.getBiomeRegionSize(),
                data.getCatalogHash(),
                reason,
                data.isExplicitWrap());
            String currentCatalogHash = catalog != null ? catalog.getHash() : "";
            if (data.getCatalogHash() != null && !data.getCatalogHash()
                .isEmpty()
                && !data.getCatalogHash()
                    .equals(currentCatalogHash)) {
                WorldClimateController.LOG.warn(
                    "WCC catalog hash changed since world creation (saved={}, current={}); placement may shift in new chunks (diagnostic only, algorithmVersion={})",
                    data.getCatalogHash(),
                    currentCatalogHash,
                    data.getAlgorithmVersion());
            }
        }
        if (data == null) {
            data = WccWorldData.loadOrCreate(world);
        }
        if (data != null) {
            if (createdNewData) {
                data.setMode(info.getMode());
                data.setReason(info.getReason());
                data.setAlgorithmVersion(info.getAlgorithmVersion());
                data.setClimateVariation(info.getClimateVariation());
                data.setBiomeRegionSize(info.getBiomeRegionSize());
                data.setCatalogHash(info.getCatalogHash());
                data.setExplicitWrap(info.isExplicitWrap());
                data.markDirty();
            }
        } else {
            WorldClimateController.LOG.warn("WCC could not access world map storage; world mode is not persisted");
        }

        WccWorldRuntime runtime = null;
        if (plan != null && plan.activeRuntime != null) {
            WccWorldRuntime prepared = plan.activeRuntime;
            plan.activeRuntime = null;
            WorldSyncInfo preparedInfo = prepared.getSyncInfo();
            boolean reusable = preparedInfo.getSeed() == info.getSeed() && preparedInfo.getWorldTypeId()
                .equals(info.getWorldTypeId())
                && preparedInfo.getMode() == info.getMode()
                && preparedInfo.getBiomeRegionSize() == info.getBiomeRegionSize()
                && preparedInfo.getClimateParams()
                    .equals(info.getClimateParams());
            if (reusable) {
                prepared.updateSyncInfo(info);
                runtime = prepared;
            } else {
                prepared.close();
            }
        }
        if (runtime == null) {
            runtime = RuntimeFactory.create(info, catalog, adapter, null);
        }
        WorldRuntimeRegistry.attach(world, runtime);
        WorldClimateController.LOG.info(
            "WCC world ready: mode={}, reason={}, algorithm={}, variation={}, regionSize={}, catalogAccepted={}, adapter={}",
            info.getMode(),
            info.getReason(),
            info.getAlgorithmVersion(),
            info.getClimateVariation(),
            info.getBiomeRegionSize(),
            catalog != null ? catalog.getStats()
                .getAccepted() : 0,
            adapter != null ? adapter.getId() : "none");
        if (info.getMode() == GeneratorMode.PASSIVE && REASON_EXISTING_WORLD.equals(info.getReason())) {
            WorldClimateController.LOG.warn(
                "WorldClimateController: existing world without WCC data detected; running in PASSIVE mode. Use /wcc_mode wrap confirm to enable WRAP for new chunks (causes a seam).");
        }
        LayerBuilder.clearPendingWorld();
    }

    @SubscribeEvent
    public void onWorldUnload(WorldEvent.Unload event) {
        World world = event != null ? event.world : null;
        if (world == null) {
            return;
        }
        if (world.isRemote) {
            WorldRuntimeRegistry.onClientWorldUnload(world);
        } else {
            WorldRuntimeRegistry.detach(world);
        }
    }

    /** Injects WCC's common land biomes into the vanilla spawn search list before createSpawnPosition runs. */
    @SubscribeEvent
    public void onCreateSpawnPosition(WorldEvent.CreateSpawnPosition event) {
        World world = event != null ? event.world : null;
        if (world == null || world.isRemote) {
            return;
        }
        PreparedWorld plan = LayerBuilder.getPendingWorld();
        if (plan == null || plan.prepareThread != Thread.currentThread()
            || plan.effectiveMode != GeneratorMode.WRAP
            || plan.activeRuntime == null
            || plan.spawnListApplied) {
            return;
        }
        plan.spawnListApplied = true;
        BiomeCatalog catalog = plan.catalog;
        if (catalog == null) {
            return;
        }
        List<BiomeGenBase> spawnBiomes = new ArrayList<BiomeGenBase>();
        IdentityHashMap<BiomeGenBase, Boolean> seen = new IdentityHashMap<BiomeGenBase, Boolean>();
        for (BiomeDescriptor descriptor : catalog.getDescriptors()) {
            BiomeGenBase biome = descriptor.getBiome();
            if (biome == null || !descriptor.hasRole(BiomeRole.LAND) || descriptor.getWeight() < 0.05D) {
                continue;
            }
            if (descriptor.isRare() || seen.put(biome, Boolean.TRUE) != null) {
                continue;
            }
            spawnBiomes.add(biome);
        }
        if (spawnBiomes.isEmpty()) {
            return;
        }
        try {
            List<BiomeGenBase> target = world.getWorldChunkManager()
                .getBiomesToSpawnIn();
            target.clear();
            target.addAll(spawnBiomes);
            WorldClimateController.LOG.info(
                "WCC WRAP spawn search will use {} land biomes from the catalog (vanilla allowed list replaced for this world)",
                spawnBiomes.size());
        } catch (Throwable throwable) {
            WorldClimateController.LOG
                .warn("WCC could not adjust spawn biome list; vanilla spawn search remains", throwable);
        }
    }

    @SubscribeEvent
    public void onClientDisconnect(
        cpw.mods.fml.common.network.FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        WorldRuntimeRegistry.onClientDisconnect();
    }

    @SubscribeEvent
    public void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        EntityPlayer player = event != null ? event.player : null;
        if (!(player instanceof EntityPlayerMP) || player.worldObj == null || player.worldObj.isRemote) {
            return;
        }
        EntityPlayerMP mp = (EntityPlayerMP) player;
        World overworld = DimensionManager.getWorld(0);
        WccWorldRuntime runtime = WorldRuntimeRegistry.get(overworld != null ? overworld : mp.worldObj);
        if (runtime == null) {
            return;
        }
        com.marrybye.worldclimatecontroller.network.WccNetwork.sendWorldSync(mp, runtime.getSyncInfo());
        if (runtime.getMode() == GeneratorMode.PASSIVE && REASON_EXISTING_WORLD.equals(
            runtime.getSyncInfo()
                .getReason())) {
            mp.addChatMessage(new ChatComponentTranslation("wcc.chat.existing_passive"));
        }
    }

    public static void onServerStopping() {
        LayerBuilder.clearPendingWorld();
        ForeignOwnerTracker.clear();
        UnknownBiomeReporter.clear();
        WorldRuntimeRegistry.clear();
        WorldRuntimeRegistry.clearClientSyncInfo();
    }

    /** Registers both Forge and FML event bus handlers. */
    public static void register() {
        WccWorldEvents handler = new WccWorldEvents();
        MinecraftForge.EVENT_BUS.register(handler);
        cpw.mods.fml.common.FMLCommonHandler.instance()
            .bus()
            .register(handler);
    }
}
