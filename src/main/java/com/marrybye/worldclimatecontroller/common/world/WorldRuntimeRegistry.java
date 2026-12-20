package com.marrybye.worldclimatecontroller.common.world;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.world.World;
import net.minecraft.world.WorldType;

import com.marrybye.worldclimatecontroller.Config;
import com.marrybye.worldclimatecontroller.WorldClimateController;
import com.marrybye.worldclimatecontroller.catalog.BiomeCatalog;
import com.marrybye.worldclimatecontroller.catalog.GeneratorAdapter;
import com.marrybye.worldclimatecontroller.catalog.GeneratorAdapters;
import com.marrybye.worldclimatecontroller.catalog.GeneratorMode;

/**
 * Maps loaded {@link World} instances to their {@link WccWorldRuntime}. Runtimes (and their bounded climate caches)
 * are removed and closed on world unload, and a weak map prevents leaks if an unload event is ever missed.
 */
public final class WorldRuntimeRegistry {

    private static final Map<World, WccWorldRuntime> RUNTIMES = new WeakHashMap<World, WccWorldRuntime>();
    private static final Object LOCK = new Object();
    private static volatile WorldSyncInfo clientSyncInfo;

    private WorldRuntimeRegistry() {}

    public static void attach(World world, WccWorldRuntime runtime) {
        if (world == null) {
            if (runtime != null) {
                runtime.close();
            }
            return;
        }
        WccWorldRuntime previous;
        synchronized (LOCK) {
            previous = RUNTIMES.put(world, runtime);
        }
        if (previous != null && previous != runtime) {
            previous.close();
        }
    }

    public static WccWorldRuntime get(World world) {
        if (world == null) {
            return null;
        }
        synchronized (LOCK) {
            return RUNTIMES.get(world);
        }
    }

    public static void detach(World world) {
        if (world == null) {
            return;
        }
        WccWorldRuntime removed;
        synchronized (LOCK) {
            removed = RUNTIMES.remove(world);
        }
        if (removed != null) {
            removed.close();
        }
    }

    /** Clears and closes every attached runtime (server stop / world unload cleanup). */
    public static void clear() {
        List<WccWorldRuntime> snapshot;
        synchronized (LOCK) {
            snapshot = new ArrayList<WccWorldRuntime>(RUNTIMES.values());
            RUNTIMES.clear();
        }
        for (WccWorldRuntime runtime : snapshot) {
            if (runtime != null) {
                runtime.close();
            }
        }
    }

    public static WorldSyncInfo getClientSyncInfo() {
        return clientSyncInfo;
    }

    public static void clearClientSyncInfo() {
        clientSyncInfo = null;
    }

    /**
     * Called on the client main thread when a sync packet arrives. Builds the client runtime from synced server
     * parameters and attaches it to the current client world for API temperature/snow/color queries.
     */
    public static WccWorldRuntime applyClientSync(World clientWorld, WorldSyncInfo info) {
        clientSyncInfo = info;
        if (clientWorld == null || clientWorld.provider == null || clientWorld.provider.dimensionId != 0) {
            return null;
        }
        BiomeCatalog catalog = RuntimeFactory.buildCatalog(configDir());
        WorldType type = WorldType.parseWorldType(info.getWorldTypeId());
        GeneratorAdapter adapter = GeneratorAdapters.select(type, info.getSeed());
        WorldSyncInfo effective = info;
        if (effective.getMode() == GeneratorMode.WRAP && adapter == null) {
            effective = effective.withModeAndReason(GeneratorMode.PASSIVE, "unsupported-world-type");
        }
        WccWorldRuntime runtime = RuntimeFactory.create(effective, catalog, adapter, null);
        attach(clientWorld, runtime);
        WorldClimateController.LOG
            .info("Client synced WCC world: mode={}, reason={}", effective.getMode(), effective.getReason());
        return runtime;
    }

    public static void onClientWorldLoad(World clientWorld) {
        detach(clientWorld);
        WorldSyncInfo info = clientSyncInfo;
        if (info != null && clientWorld != null
            && clientWorld.provider != null
            && clientWorld.provider.dimensionId == 0) {
            applyClientSync(clientWorld, info);
        }
    }

    /** Keeps the synced snapshot across dimension changes; a disconnect clears it explicitly. */
    public static void onClientWorldUnload(World clientWorld) {
        detach(clientWorld);
    }

    public static void onClientDisconnect() {
        clientSyncInfo = null;
    }

    public static File configDir() {
        File file = Config.getConfigFile();
        return file == null ? null : file.getParentFile();
    }
}
