package com.marrybye.worldclimatecontroller.api;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.world.biome.BiomeGenBase;

/** Global declarative registry of every biome that WCC may place. */
public final class BiomeRegistry {

    private static final List<BiomeDescriptor> DESCRIPTORS = new ArrayList<BiomeDescriptor>();

    private BiomeRegistry() {}

    /**
     * Registers a descriptor. Re-registering the same biome, mod id, profile, roles and climate/height constraints
     * replaces the previous descriptor. An explicit descriptor replaces any best-effort {@code auto} descriptors for
     * that biome.
     */
    public static synchronized void register(BiomeDescriptor descriptor) {
        if (descriptor == null || descriptor.getBiome() == null) {
            return;
        }
        boolean explicit = !"auto".equals(descriptor.getModId());
        for (int i = DESCRIPTORS.size() - 1; i >= 0; i--) {
            BiomeDescriptor existing = DESCRIPTORS.get(i);
            if (existing.getBiome() != descriptor.getBiome()) {
                continue;
            }
            if (explicit && "auto".equals(existing.getModId())) {
                DESCRIPTORS.remove(i);
                continue;
            }
            if (existing.getModId()
                .equals(descriptor.getModId())
                && existing.getProfileKey()
                    .equals(descriptor.getProfileKey())
                && existing.getRoles()
                    .equals(descriptor.getRoles())
                && existing.getMinTemperatureBand() == descriptor.getMinTemperatureBand()
                && existing.getMaxTemperatureBand() == descriptor.getMaxTemperatureBand()
                && existing.getMinTemperature() == descriptor.getMinTemperature()
                && existing.getMaxTemperature() == descriptor.getMaxTemperature()
                && existing.getMinHumidity() == descriptor.getMinHumidity()
                && existing.getMaxHumidity() == descriptor.getMaxHumidity()
                && existing.getMinTerrainHeight() == descriptor.getMinTerrainHeight()
                && existing.getMaxTerrainHeight() == descriptor.getMaxTerrainHeight()) {
                DESCRIPTORS.remove(i);
            }
        }
        DESCRIPTORS.add(descriptor);
    }

    public static synchronized boolean contains(BiomeGenBase biome) {
        for (BiomeDescriptor descriptor : DESCRIPTORS) {
            if (descriptor.getBiome() == biome) {
                return true;
            }
        }
        return false;
    }

    public static synchronized boolean containsMod(String modId) {
        for (BiomeDescriptor descriptor : DESCRIPTORS) {
            if (descriptor.getModId()
                .equals(modId)) {
                return true;
            }
        }
        return false;
    }

    public static synchronized List<BiomeDescriptor> descriptors() {
        return Collections.unmodifiableList(new ArrayList<BiomeDescriptor>(DESCRIPTORS));
    }

    public static synchronized void clear() {
        DESCRIPTORS.clear();
    }

    public static synchronized void removeMod(String modId) {
        if (modId == null) {
            return;
        }
        for (int i = DESCRIPTORS.size() - 1; i >= 0; i--) {
            if (DESCRIPTORS.get(i)
                .getModId()
                .equals(modId)) {
                DESCRIPTORS.remove(i);
            }
        }
    }
}
