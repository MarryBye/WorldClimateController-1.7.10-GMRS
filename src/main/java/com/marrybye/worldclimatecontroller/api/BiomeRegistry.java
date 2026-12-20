package com.marrybye.worldclimatecontroller.api;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.world.biome.BiomeGenBase;

import com.marrybye.worldclimatecontroller.catalog.Confidence;
import com.marrybye.worldclimatecontroller.catalog.DescriptorProvenance;

/**
 * Global declarative registry of every biome that WCC may place.
 *
 * <p>
 * This class is the compatibility API used by older MarryBye mods (RWG, Aqua Acrobatics, Neorism). Registrations are
 * mirrored into the canonical {@link com.marrybye.worldclimatecontroller.catalog.BiomeRegistry} so they participate in
 * the refactored catalog/selector stack as well, while legacy callers of {@link #descriptors()} and
 * {@link BiomeSelectionEngine} keep receiving their original descriptor objects.
 */
public final class BiomeRegistry {

    private static final List<BiomeDescriptor> DESCRIPTORS = new ArrayList<BiomeDescriptor>();
    private static final Map<BiomeDescriptor, com.marrybye.worldclimatecontroller.catalog.BiomeDescriptor> CONVERTED = new IdentityHashMap<BiomeDescriptor, com.marrybye.worldclimatecontroller.catalog.BiomeDescriptor>();
    private static volatile List<BiomeDescriptor> snapshot = Collections.emptyList();
    private static volatile long version;

    private BiomeRegistry() {}

    private static void publish() {
        snapshot = Collections.unmodifiableList(new ArrayList<BiomeDescriptor>(DESCRIPTORS));
        version++;
    }

    /** Monotonic version of the registry; bumped whenever descriptors are added, replaced or removed. */
    public static long getVersion() {
        return version;
    }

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
                removeAt(i);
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
                removeAt(i);
            }
        }
        DESCRIPTORS.add(descriptor);
        com.marrybye.worldclimatecontroller.catalog.BiomeDescriptor converted = convert(descriptor);
        CONVERTED.put(descriptor, converted);
        com.marrybye.worldclimatecontroller.catalog.BiomeRegistry.register(converted);
        publish();
    }

    private static void removeAt(int index) {
        BiomeDescriptor removed = DESCRIPTORS.remove(index);
        com.marrybye.worldclimatecontroller.catalog.BiomeDescriptor converted = CONVERTED.remove(removed);
        if (converted != null) {
            com.marrybye.worldclimatecontroller.catalog.BiomeRegistry.remove(converted);
        }
    }

    /** Converts a legacy descriptor into the canonical catalog descriptor shape (preserving all public fields). */
    static com.marrybye.worldclimatecontroller.catalog.BiomeDescriptor convert(BiomeDescriptor descriptor) {
        List<com.marrybye.worldclimatecontroller.catalog.BiomeRole> roles = new ArrayList<com.marrybye.worldclimatecontroller.catalog.BiomeRole>();
        for (BiomeRole role : descriptor.getRoles()) {
            if (role == null) {
                continue;
            }
            try {
                roles.add(com.marrybye.worldclimatecontroller.catalog.BiomeRole.valueOf(role.name()));
            } catch (IllegalArgumentException ignored) {}
        }
        com.marrybye.worldclimatecontroller.catalog.BiomeDescriptor.Builder builder = com.marrybye.worldclimatecontroller.catalog.BiomeDescriptor
            .builder(descriptor.getBiome(), descriptor.getModId())
            .roles(roles.toArray(new com.marrybye.worldclimatecontroller.catalog.BiomeRole[0]))
            .temperatureBands(descriptor.getMinTemperatureBand(), descriptor.getMaxTemperatureBand())
            .temperatureRange(descriptor.getMinTemperature(), descriptor.getMaxTemperature())
            .humidity(descriptor.getMinHumidity(), descriptor.getMaxHumidity())
            .terrainHeight(descriptor.getMinTerrainHeight(), descriptor.getMaxTerrainHeight())
            .priority(descriptor.getPriority())
            .weight(descriptor.getWeight())
            .placementScale(descriptor.getPlacementScale())
            .profile(descriptor.getProfileKey())
            .worldTypes(
                descriptor.getWorldTypes()
                    .toArray(new String[0]))
            .grassColor(descriptor.getGrassColor())
            .foliageColor(descriptor.getFoliageColor())
            .waterColor(descriptor.getWaterColor())
            .provenance(DescriptorProvenance.API)
            .confidence(Confidence.HIGH)
            .enabled(true);
        return builder.build();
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

    public static List<BiomeDescriptor> descriptors() {
        return snapshot;
    }

    public static synchronized void clear() {
        for (BiomeDescriptor descriptor : DESCRIPTORS) {
            com.marrybye.worldclimatecontroller.catalog.BiomeDescriptor converted = CONVERTED.remove(descriptor);
            if (converted != null) {
                com.marrybye.worldclimatecontroller.catalog.BiomeRegistry.remove(converted);
            }
        }
        DESCRIPTORS.clear();
        CONVERTED.clear();
        publish();
    }

    public static synchronized void removeMod(String modId) {
        if (modId == null) {
            return;
        }
        for (int i = DESCRIPTORS.size() - 1; i >= 0; i--) {
            if (DESCRIPTORS.get(i)
                .getModId()
                .equals(modId)) {
                removeAt(i);
            }
        }
        publish();
    }
}
