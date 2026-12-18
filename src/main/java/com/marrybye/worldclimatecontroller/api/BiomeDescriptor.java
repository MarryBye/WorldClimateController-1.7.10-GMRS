package com.marrybye.worldclimatecontroller.api;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;

import net.minecraft.world.biome.BiomeGenBase;

/**
 * Declarative WCC biome description: where this biome may appear, how rare it is and which world types allow it.
 */
public final class BiomeDescriptor {

    private final BiomeGenBase biome;
    private final String modId;
    private final EnumSet<BiomeRole> roles = EnumSet.noneOf(BiomeRole.class);
    private int minTemperatureBand = ClimateBands.BAND_FROZEN;
    private int maxTemperatureBand = ClimateBands.BAND_HOT;
    private float minTemperature = -2.0F;
    private float maxTemperature = 2.0F;
    private float minHumidity = -1.0F;
    private float maxHumidity = 1.0F;
    private int minTerrainHeight = 0;
    private int maxTerrainHeight = 255;
    private int priority;
    private float weight = 1.0F;
    private String profileKey = "";
    private final Set<String> worldTypes = new HashSet<String>();

    public BiomeDescriptor(BiomeGenBase biome, String modId) {
        this.biome = biome;
        this.modId = modId == null ? "unknown" : modId;
        this.roles.add(BiomeRole.LAND);
    }

    public BiomeGenBase getBiome() {
        return biome;
    }

    public String getModId() {
        return modId;
    }

    public Set<BiomeRole> getRoles() {
        return Collections.unmodifiableSet(roles);
    }

    public BiomeDescriptor roles(BiomeRole... newRoles) {
        roles.clear();
        if (newRoles != null) {
            for (BiomeRole role : newRoles) {
                if (role != null) {
                    roles.add(role);
                }
            }
        }
        if (roles.isEmpty()) {
            roles.add(BiomeRole.LAND);
        }
        return this;
    }

    public BiomeDescriptor role(BiomeRole role) {
        if (role != null) {
            roles.add(role);
        }
        return this;
    }

    /** Inclusive temperature band range, 0 (Frozen) through 4 (Hot). */
    public BiomeDescriptor temperatureBands(int minBand, int maxBand) {
        this.minTemperatureBand = Math
            .max(ClimateBands.BAND_FROZEN, Math.min(ClimateBands.BAND_HOT, Math.min(minBand, maxBand)));
        this.maxTemperatureBand = Math
            .max(ClimateBands.BAND_FROZEN, Math.min(ClimateBands.BAND_HOT, Math.max(minBand, maxBand)));
        return this;
    }

    public BiomeDescriptor temperatureBand(int band) {
        return temperatureBands(band, band);
    }

    /** Optional raw climate temperature range (roughly [-1, 1]) for sub-band edges such as RWG's cold-snowy belt. */
    public BiomeDescriptor temperatureRange(float min, float max) {
        this.minTemperature = Math.min(min, max);
        this.maxTemperature = Math.max(min, max);
        return this;
    }

    public BiomeDescriptor humidity(float min, float max) {
        this.minHumidity = Math.max(-1.0F, Math.min(min, max));
        this.maxHumidity = Math.min(1.0F, Math.max(min, max));
        return this;
    }

    public BiomeDescriptor terrainHeight(int minY, int maxY) {
        this.minTerrainHeight = Math.max(0, Math.min(255, Math.min(minY, maxY)));
        this.maxTerrainHeight = Math.max(0, Math.min(255, Math.max(minY, maxY)));
        return this;
    }

    /**
     * Positive priority marks an exclusive owner tier (the highest positive tier wins, used for water biome owners
     * such as Aqua Acrobatics). Zero or negative values simply participate in weighted land selection.
     */
    public BiomeDescriptor priority(int priority) {
        this.priority = priority;
        return this;
    }

    public BiomeDescriptor weight(float weight) {
        this.weight = Math.max(0.0F, weight);
        return this;
    }

    /**
     * Optional world-type adapter key. RWG uses this to map several terrain profiles that share one display
     * BiomeGenBase
     * back to the matching RealisticBiomeBase; vanilla/Aqua descriptors leave it empty.
     */
    public BiomeDescriptor profile(String profileKey) {
        this.profileKey = profileKey == null ? "" : profileKey;
        return this;
    }

    public String getProfileKey() {
        return profileKey;
    }

    /** Restrict this descriptor to world type ids; empty means every world type. */
    public BiomeDescriptor worldTypes(String... ids) {
        worldTypes.clear();
        if (ids != null) {
            worldTypes.addAll(Arrays.asList(ids));
        }
        return this;
    }

    public int getMinTemperatureBand() {
        return minTemperatureBand;
    }

    public int getMaxTemperatureBand() {
        return maxTemperatureBand;
    }

    public float getMinTemperature() {
        return minTemperature;
    }

    public float getMaxTemperature() {
        return maxTemperature;
    }

    public float getMinHumidity() {
        return minHumidity;
    }

    public float getMaxHumidity() {
        return maxHumidity;
    }

    public int getMinTerrainHeight() {
        return minTerrainHeight;
    }

    public int getMaxTerrainHeight() {
        return maxTerrainHeight;
    }

    public int getPriority() {
        return priority;
    }

    public float getWeight() {
        return weight;
    }

    public boolean availableFor(String worldTypeId) {
        return worldTypes.isEmpty() || worldTypeId == null || worldTypes.contains(worldTypeId);
    }

    public boolean matches(PlacementContext context) {
        if (!availableFor(context.getWorldTypeId())) {
            return false;
        }
        if (!roles.contains(context.getRole())) {
            return false;
        }
        if (context.getTemperatureBand() < minTemperatureBand || context.getTemperatureBand() > maxTemperatureBand) {
            return false;
        }
        if (context.getTemperature() < minTemperature || context.getTemperature() > maxTemperature) {
            return false;
        }
        if (context.getHumidity() < minHumidity || context.getHumidity() > maxHumidity) {
            return false;
        }
        if (context.hasKnownTerrainHeight()) {
            int height = context.getTerrainHeight();
            if (height < minTerrainHeight || height > maxTerrainHeight) {
                return false;
            }
        }
        return true;
    }

    public String stableKey() {
        return (biome == null ? 0 : biome.biomeID) + ":"
            + (biome == null ? "" : biome.biomeName)
            + ":"
            + modId
            + ":"
            + profileKey;
    }
}
