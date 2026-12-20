package com.marrybye.worldclimatecontroller.common.gen;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

import net.minecraft.world.WorldType;
import net.minecraft.world.biome.WorldChunkManager;
import net.minecraft.world.gen.layer.GenLayer;
import net.minecraft.world.gen.layer.GenLayerHills;
import net.minecraftforge.event.terraingen.WorldTypeEvent;

import com.marrybye.worldclimatecontroller.catalog.BiomeCatalog;
import com.marrybye.worldclimatecontroller.catalog.BiomeSelector;
import com.marrybye.worldclimatecontroller.catalog.ForeignOwnerTracker;
import com.marrybye.worldclimatecontroller.catalog.GeneratorAdapter;
import com.marrybye.worldclimatecontroller.catalog.GeneratorAdapters;
import com.marrybye.worldclimatecontroller.catalog.GeneratorMode;
import com.marrybye.worldclimatecontroller.catalog.SelectionMetrics;
import com.marrybye.worldclimatecontroller.common.world.PreparedWorld;
import com.marrybye.worldclimatecontroller.common.world.WccWorldRuntime;
import com.marrybye.worldclimatecontroller.core.ClimateMap;

import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/**
 * Injects WCC's base layer into vanilla-style generator stacks without mixins.
 *
 * <p>
 * Forge 1.7.10 fires {@link WorldTypeEvent.InitBiomeGens} from {@code WorldChunkManager} after
 * {@code GenLayer.initializeAllBiomeGenerators} built the complete stack. The event exposes the final
 * {@code GenLayer[]} but not the intermediate base layer returned by {@code WorldType.getBiomeLayer}. The base layer
 * is the {@code parent} of the {@code GenLayerHills} instance in the stack; WCC walks that parent chain with Forge's
 * obfuscation-aware reflection helper, validates that the expected vanilla structure exists, and wraps only that
 * parent with {@link WccBaseLayer}. If another mod modified the stack or the structure is not the expected vanilla
 * chain, WCC does not touch it and reports PASSIVE. Mixins are therefore not required.
 */
public final class LayerBuilder {

    private static final ThreadLocal<ExplicitBuild> EXPLICIT_BUILD = new ThreadLocal<ExplicitBuild>();

    private static volatile PreparedWorld pendingWorld;

    private static final class ExplicitBuild {

        final GeneratorMode mode;
        final LayerSelectionContext context;
        final GeneratorAdapter adapter;

        boolean injected;
        boolean foreignDetected;
        String failureReason;

        ExplicitBuild(GeneratorMode mode, LayerSelectionContext context, GeneratorAdapter adapter) {
            this.mode = mode;
            this.context = context;
            this.adapter = adapter;
        }
    }

    public static final class BuiltLayers {

        private final GenLayer[] layers;
        private final boolean injected;
        private final boolean foreignDetected;
        private final String failureReason;

        BuiltLayers(GenLayer[] layers, boolean injected, boolean foreignDetected, String failureReason) {
            this.layers = layers;
            this.injected = injected;
            this.foreignDetected = foreignDetected;
            this.failureReason = failureReason;
        }

        public GenLayer[] getLayers() {
            return layers;
        }

        public GenLayer getGenerationLayer() {
            return layers[0];
        }

        public GenLayer getIndexLayer() {
            return layers[1];
        }

        public boolean isInjected() {
            return injected;
        }

        public boolean isForeignDetected() {
            return foreignDetected;
        }

        public String getFailureReason() {
            return failureReason;
        }
    }

    public LayerBuilder() {}

    /** Installs the server-side world plan prepared at server-about-to-start. */
    public static void setPendingWorld(PreparedWorld plan) {
        pendingWorld = plan;
    }

    public static PreparedWorld getPendingWorld() {
        return pendingWorld;
    }

    public static void clearPendingWorld() {
        pendingWorld = null;
    }

    /**
     * Builds a fresh vanilla stack for preview/audit/tests, wrapping only the base selection step when
     * {@code mode == WRAP}; in PASSIVE mode the raw stack is returned untouched.
     */
    public static BuiltLayers buildStack(long seed, WorldType type, GeneratorMode mode, LayerSelectionContext context,
        GeneratorAdapter adapter) {
        WorldType effectiveType = type == null ? WorldType.DEFAULT : type;
        ExplicitBuild build = new ExplicitBuild(mode, context, adapter);
        ExplicitBuild previous = EXPLICIT_BUILD.get();
        EXPLICIT_BUILD.set(build);
        GenLayer[] layers;
        try {
            layers = GenLayer.initializeAllBiomeGenerators(seed, effectiveType);
            GenLayer[] original = layers.clone();
            if (mode == GeneratorMode.WRAP && context != null) {
                if (adapter != null && !safeSupports(adapter, effectiveType, seed)) {
                    build.failureReason = "unsupported-world-type";
                } else {
                    boolean injected = injectBaseLayer(seed, layers, context);
                    build.injected = injected;
                    if (!injected) {
                        build.failureReason = "unsupported-layer-stack";
                    }
                }
            }
            // WorldChunkManager posts this event after initializeAllBiomeGenerators; standalone preview/audit/test
            // stacks post the same event so optional-mod hooks see the same call shape. In live worlds the registered
            // LayerBuilder listener also runs; injection is idempotent and foreign stack replacement is detected below.
            try {
                WorldTypeEvent.InitBiomeGens event = new WorldTypeEvent.InitBiomeGens(effectiveType, seed, layers);
                net.minecraftforge.common.MinecraftForge.TERRAIN_GEN_BUS.post(event);
                if (event.newBiomeGens != null) {
                    if (isModified(event.newBiomeGens, original)) {
                        build.foreignDetected = true;
                    }
                    layers = event.newBiomeGens;
                }
            } catch (Throwable ignored) {
                // Minimal unit-test environments may not have a usable Forge event bus; the direct injection above
                // already produced the WCC stack and optional mods are absent in that environment.
            }
        } finally {
            if (previous == null) {
                EXPLICIT_BUILD.remove();
            } else {
                EXPLICIT_BUILD.set(previous);
            }
        }
        return new BuiltLayers(layers, build.injected, build.foreignDetected, build.failureReason);
    }

    /** Builds a WRAP stack using only supplied climate/catalog/selector data without touching any running world. */
    public static BuiltLayers buildWrapStack(long seed, WorldType type, String worldTypeId, ClimateMap climateMap,
        BiomeCatalog catalog, BiomeSelector selector, GeneratorAdapter adapter, SelectionMetrics metrics) {
        LayerSelectionContext context = new LayerSelectionContext(
            seed,
            0,
            worldTypeId,
            climateMap,
            catalog,
            selector,
            metrics);
        return buildStack(seed, type, GeneratorMode.WRAP, context, adapter);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onInitBiomeGens(WorldTypeEvent.InitBiomeGens event) {
        if (event == null || event.newBiomeGens == null || event.originalBiomeGens == null) {
            return;
        }
        boolean foreignChanged = isModified(event.newBiomeGens, event.originalBiomeGens);

        ExplicitBuild explicit = EXPLICIT_BUILD.get();
        if (explicit != null) {
            if (foreignChanged) {
                explicit.foreignDetected = true;
                return;
            }
            if (explicit.mode == GeneratorMode.WRAP && explicit.context != null) {
                if (explicit.adapter != null && !safeSupports(explicit.adapter, event.worldType, event.seed)) {
                    explicit.failureReason = "unsupported-world-type";
                    return;
                }
                boolean injected = injectBaseLayer(event.seed, event.newBiomeGens, explicit.context);
                explicit.injected = injected;
                if (!injected) {
                    explicit.failureReason = "unsupported-layer-stack";
                }
            }
            return;
        }

        PreparedWorld plan = pendingWorld;
        if (plan != null && Thread.currentThread() == plan.prepareThread && !plan.consumed) {
            plan.consumed = true;
            if (foreignChanged) {
                plan.effectiveMode = GeneratorMode.PASSIVE;
                plan.effectiveReason = "foreign-biome-source";
                ForeignOwnerTracker.recordForeign(event.seed, typeName(event.worldType));
                return;
            }
            if (plan.effectiveMode != GeneratorMode.WRAP) {
                return;
            }
            GeneratorAdapter adapter = GeneratorAdapters.select(event.worldType, event.seed);
            if (adapter == null) {
                plan.effectiveMode = GeneratorMode.PASSIVE;
                plan.effectiveReason = "unsupported-world-type";
                return;
            }
            if (adapter.isForeignOwnerOfBiomeSource(event.worldType, event.seed)) {
                plan.effectiveMode = GeneratorMode.PASSIVE;
                plan.effectiveReason = "foreign-biome-source";
                return;
            }
            WccWorldRuntime runtime = plan.createRuntime(event.seed, typeName(event.worldType), adapter);
            LayerSelectionContext context = runtime.getLayerContext();
            if (context == null) {
                plan.effectiveMode = GeneratorMode.PASSIVE;
                plan.effectiveReason = "runtime-without-layer-context";
                plan.activeRuntime = null;
                runtime.close();
                return;
            }
            boolean injected = injectBaseLayer(event.seed, event.newBiomeGens, context);
            if (injected) {
                plan.layerInjected = true;
            } else {
                plan.effectiveMode = GeneratorMode.PASSIVE;
                plan.effectiveReason = "unsupported-layer-stack";
                plan.activeSelectionContext = null;
                plan.activeRuntime = null;
                runtime.close();
            }
            return;
        }

        if (foreignChanged) {
            ForeignOwnerTracker.recordForeign(event.seed, typeName(event.worldType));
        }
    }

    private static boolean safeSupports(GeneratorAdapter adapter, WorldType type, long seed) {
        try {
            return adapter.supports(type, seed);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static String typeName(WorldType type) {
        return type == null ? "default" : type.getWorldTypeName();
    }

    private static boolean isModified(GenLayer[] current, GenLayer[] original) {
        if (current.length != original.length) {
            return true;
        }
        for (int i = 0; i < current.length; i++) {
            if (current[i] != original[i]) {
                return true;
            }
        }
        return false;
    }

    /**
     * Locates the parent field of a GenLayer without relying on MCP/SRG name remapping, which differs between the
     * development environment and production Forge runtime. Vanilla {@code GenLayer} declares exactly one non-static
     * reference field of type GenLayer ({@code parent}); subclasses such as {@code GenLayerHills} add other GenLayer
     * fields (the river layer) that must not be mistaken for the parent.
     */
    private static Field findGenLayerParentField(GenLayer layer) {
        if (layer == null) {
            return null;
        }
        Field fallback = null;
        for (Field field : GenLayer.class.getDeclaredFields()) {
            if (java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
                continue;
            }
            if (!GenLayer.class.isAssignableFrom(field.getType())) {
                continue;
            }
            if (fallback == null) {
                fallback = field;
            }
            try {
                field.setAccessible(true);
                if (field.get(layer) instanceof GenLayer) {
                    return field;
                }
            } catch (Throwable ignored) {}
        }
        return fallback;
    }

    /**
     * Collects all GenLayer nodes reachable from {@code root} through reference fields whose type is a GenLayer
     * subclass. Vanilla's {@code GenLayerRiverMix} stores its two input chains in private fields instead of
     * {@code parent}, so a plain parent walk from {@code layers[0]} would stop immediately; walking typed reference
     * fields discovers the whole tree without hardcoding obfuscated field names.
     */
    private static List<GenLayer> collectReachableLayers(GenLayer root) {
        List<GenLayer> found = new ArrayList<GenLayer>();
        if (root == null) {
            return found;
        }
        Set<GenLayer> seen = Collections.newSetFromMap(new IdentityHashMap<GenLayer, Boolean>());
        java.util.ArrayDeque<GenLayer> queue = new java.util.ArrayDeque<GenLayer>();
        queue.add(root);
        while (!queue.isEmpty()) {
            GenLayer layer = queue.poll();
            if (layer == null || !seen.add(layer)) {
                continue;
            }
            found.add(layer);
            for (Class<?> type = layer.getClass(); type != null
                && GenLayer.class.isAssignableFrom(type); type = type.getSuperclass()) {
                Field[] fields = type.getDeclaredFields();
                for (Field field : fields) {
                    if (java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
                        continue;
                    }
                    if (!GenLayer.class.isAssignableFrom(field.getType())) {
                        continue;
                    }
                    try {
                        field.setAccessible(true);
                        Object value = field.get(layer);
                        if (value instanceof GenLayer) {
                            queue.add((GenLayer) value);
                        }
                    } catch (Throwable ignored) {}
                }
            }
        }
        return found;
    }

    /** Returns the chain of GenLayer references from {@code root} to the first node of {@code target}, or null. */
    private static List<GenLayer> findPath(GenLayer root, Class<?> target) {
        if (root == null) {
            return null;
        }
        Set<GenLayer> seen = Collections.newSetFromMap(new IdentityHashMap<GenLayer, Boolean>());
        IdentityHashMap<GenLayer, GenLayer> previous = new IdentityHashMap<GenLayer, GenLayer>();
        java.util.ArrayDeque<GenLayer> queue = new java.util.ArrayDeque<GenLayer>();
        queue.add(root);
        seen.add(root);
        GenLayer found = null;
        while (!queue.isEmpty()) {
            GenLayer layer = queue.poll();
            if (target.isInstance(layer)) {
                found = layer;
                break;
            }
            for (Class<?> type = layer.getClass(); type != null
                && GenLayer.class.isAssignableFrom(type); type = type.getSuperclass()) {
                for (Field field : type.getDeclaredFields()) {
                    if (java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
                        continue;
                    }
                    if (!GenLayer.class.isAssignableFrom(field.getType())) {
                        continue;
                    }
                    try {
                        field.setAccessible(true);
                        Object value = field.get(layer);
                        if (value instanceof GenLayer) {
                            GenLayer next = (GenLayer) value;
                            if (seen.add(next)) {
                                previous.put(next, layer);
                                queue.add(next);
                            }
                        }
                    } catch (Throwable ignored) {}
                }
            }
        }
        if (found == null) {
            return null;
        }
        java.util.LinkedList<GenLayer> path = new java.util.LinkedList<GenLayer>();
        for (GenLayer current = found; current != null; current = previous.get(current)) {
            path.addFirst(current);
        }
        return path;
    }

    /**
     * Derives the base layer cell size in blocks from the number of GenLayerZoom instances between the final
     * generator layer and GenLayerHills. Each zoom doubles resolution starting from the 4-block final layer cells.
     */
    private static int baseCellSizeBlocks(GenLayer root, GenLayer hills) {
        List<GenLayer> path = findPath(root, GenLayerHills.class);
        if (path == null) {
            return 64;
        }
        int zooms = 0;
        for (GenLayer layer : path) {
            if (layer instanceof net.minecraft.world.gen.layer.GenLayerZoom) {
                zooms++;
            }
        }
        if (zooms <= 0 || zooms > 10) {
            return 64;
        }
        return 4 << zooms;
    }

    /**
     * Injects {@link WccBaseLayer} around the parent of {@code GenLayerHills} in the vanilla stack. Returns false
     * without modifying anything when the expected structure is not present.
     */
    public static boolean injectBaseLayer(long seed, GenLayer[] layers, LayerSelectionContext context) {
        if (layers == null || layers.length < 3 || layers[0] == null || context == null) {
            logInjectionSkip("invalid-arguments");
            return false;
        }
        try {
            List<GenLayer> reachable = collectReachableLayers(layers[0]);
            GenLayer hills = null;
            for (GenLayer layer : reachable) {
                if (layer instanceof GenLayerHills) {
                    hills = layer;
                    break;
                }
            }
            if (hills == null) {
                logInjectionSkip("no-GenLayerHills-found reachable=" + reachable.size());
                return false;
            }
            Field field = findGenLayerParentField(hills);
            if (field == null) {
                logInjectionSkip(
                    "parent-field-not-found on " + hills.getClass()
                        .getName());
                return false;
            }
            field.setAccessible(true);
            Object originalBaseObject = field.get(hills);
            if (!(originalBaseObject instanceof GenLayer)) {
                logInjectionSkip(
                    "parent-not-GenLayer type=" + (originalBaseObject == null ? "null"
                        : originalBaseObject.getClass()
                            .getName()));
                return false;
            }
            GenLayer originalBase = (GenLayer) originalBaseObject;
            if (originalBase instanceof WccBaseLayer) {
                return true;
            }
            int cellSizeBlocks = baseCellSizeBlocks(layers[0], hills);
            WccBaseLayer wrapper = new WccBaseLayer(seed, originalBase, context, cellSizeBlocks);
            field.set(hills, wrapper);
            wrapper.initWorldGenSeed(seed);
            return true;
        } catch (Throwable throwable) {
            logInjectionSkip(
                "exception " + throwable.getClass()
                    .getName() + ": " + throwable.getMessage());
            if (com.marrybye.worldclimatecontroller.Config.debugLogging) {
                com.marrybye.worldclimatecontroller.WorldClimateController.LOG
                    .debug("WCC base layer injection failure stack", throwable);
            }
            return false;
        }
    }

    private static void logInjectionSkip(String reason) {
        com.marrybye.worldclimatecontroller.WorldClimateController.LOG
            .warn("WCC base layer injection skipped: {}", reason);
    }

    /**
     * Checks whether the active {@link WorldChunkManager} stack contains WccBaseLayer. Returns {@code null} when the
     * Forge reflection layout could not be inspected, true/false when it could.
     */
    public static Boolean containsWccBaseLayer(WorldChunkManager manager) {
        if (manager == null) {
            return Boolean.FALSE;
        }
        try {
            boolean foundLayerField = false;
            for (Field field : WorldChunkManager.class.getDeclaredFields()) {
                if (java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
                    continue;
                }
                if (!GenLayer.class.isAssignableFrom(field.getType())) {
                    continue;
                }
                foundLayerField = true;
                field.setAccessible(true);
                Object value = field.get(manager);
                if (value instanceof GenLayer && layerChainContainsWcc((GenLayer) value)) {
                    return Boolean.TRUE;
                }
            }
            return foundLayerField ? Boolean.FALSE : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static WccBaseLayer findWccBaseLayer(GenLayer layer) {
        for (GenLayer reachable : collectReachableLayers(layer)) {
            if (reachable instanceof WccBaseLayer) {
                return (WccBaseLayer) reachable;
            }
        }
        return null;
    }

    public static boolean layerChainContainsWcc(GenLayer layer) {
        return findWccBaseLayer(layer) != null;
    }
}
