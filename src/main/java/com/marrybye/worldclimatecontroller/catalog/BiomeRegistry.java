package com.marrybye.worldclimatecontroller.catalog;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.world.biome.BiomeGenBase;

/**
 * Explicit Java/IMC descriptor registrations. Explicit descriptors have {@link DescriptorProvenance#API} priority and
 * replace lower-priority auto/bridge descriptors for the same biome. JSON overrides still win over all API
 * registrations. The catalog itself is built lazily per world; this registry only stores mod declarations.
 */
public final class BiomeRegistry {

    private static final List<BiomeDescriptor> DESCRIPTORS = new ArrayList<BiomeDescriptor>();
    private static volatile List<BiomeDescriptor> snapshot = Collections.emptyList();
    private static volatile long version;

    private BiomeRegistry() {}

    private static void publish() {
        snapshot = Collections.unmodifiableList(new ArrayList<BiomeDescriptor>(DESCRIPTORS));
        version++;
    }

    /** Monotonic version of the explicit registry; bumped whenever descriptors are added or replaced. */
    public static long getVersion() {
        return version;
    }

    /**
     * Registers an explicit descriptor. Re-registering a descriptor for the same biome replaces the previous explicit
     * registration for that biome.
     */
    public static synchronized void register(BiomeDescriptor descriptor) {
        if (descriptor == null || descriptor.getBiome() == null) {
            return;
        }
        for (int i = DESCRIPTORS.size() - 1; i >= 0; i--) {
            if (DESCRIPTORS.get(i)
                .getBiome() == descriptor.getBiome()) {
                DESCRIPTORS.remove(i);
            }
        }
        DESCRIPTORS.add(descriptor);
        publish();
    }

    public static synchronized boolean contains(BiomeGenBase biome) {
        if (biome == null) {
            return false;
        }
        for (BiomeDescriptor descriptor : DESCRIPTORS) {
            if (descriptor.getBiome() == biome) {
                return true;
            }
        }
        return false;
    }

    /** Removes one exact descriptor instance (used when a legacy registration is replaced or cleared). */
    public static synchronized boolean remove(BiomeDescriptor descriptor) {
        if (descriptor == null) {
            return false;
        }
        for (int i = DESCRIPTORS.size() - 1; i >= 0; i--) {
            if (DESCRIPTORS.get(i) == descriptor) {
                DESCRIPTORS.remove(i);
                publish();
                return true;
            }
        }
        return false;
    }

    public static List<BiomeDescriptor> descriptors() {
        return snapshot;
    }

    public static synchronized void clear() {
        DESCRIPTORS.clear();
        publish();
    }

    public static synchronized void removeOwner(String owner) {
        if (owner == null) {
            return;
        }
        for (int i = DESCRIPTORS.size() - 1; i >= 0; i--) {
            if (owner.equals(
                DESCRIPTORS.get(i)
                    .getOwner())) {
                DESCRIPTORS.remove(i);
            }
        }
        publish();
    }
}
