package com.marrybye.worldclimatecontroller.catalog;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.world.WorldType;

/** Registry and selection of generator adapters. Unknown world types yield no adapter and therefore PASSIVE mode. */
public final class GeneratorAdapters {

    private static final List<GeneratorAdapter> ADAPTERS = new ArrayList<GeneratorAdapter>();

    static {
        register(new VanillaGeneratorAdapter());
    }

    private GeneratorAdapters() {}

    public static synchronized void register(GeneratorAdapter adapter) {
        if (adapter == null || adapter.getId() == null) {
            return;
        }
        for (int i = ADAPTERS.size() - 1; i >= 0; i--) {
            if (adapter.getId()
                .equals(
                    ADAPTERS.get(i)
                        .getId())) {
                ADAPTERS.remove(i);
            }
        }
        ADAPTERS.add(0, adapter);
    }

    public static synchronized List<GeneratorAdapter> all() {
        return new ArrayList<GeneratorAdapter>(ADAPTERS);
    }

    public static synchronized GeneratorAdapter select(WorldType type, long seed) {
        if (type == null) {
            type = WorldType.DEFAULT;
        }
        for (GeneratorAdapter adapter : ADAPTERS) {
            try {
                if (adapter.supports(type, seed)) {
                    return adapter;
                }
            } catch (Throwable ignored) {
                // A misbehaving optional adapter is skipped; WCC falls back to PASSIVE if nothing else supports.
            }
        }
        return null;
    }

    public static synchronized void clearCustomAdapters() {
        ADAPTERS.clear();
        ADAPTERS.add(new VanillaGeneratorAdapter());
    }
}
