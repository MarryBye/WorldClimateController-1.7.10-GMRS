package com.marrybye.worldclimatecontroller.catalog;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

import net.minecraft.world.biome.BiomeGenBase;

import com.marrybye.worldclimatecontroller.core.ClimateBands;

/**
 * Declarative WCC biome description: placement role, climate envelope, terrain class, weight, rarity, world types
 * and provenance. Instances are immutable once built; use {@link #toBuilder()} to derive an override.
 */
public final class BiomeDescriptor {

    private final BiomeGenBase biome;
    private final String owner;
    private final String key;
    private final EnumSet<BiomeRole> roles;
    private final int minTemperatureBand;
    private final int maxTemperatureBand;
    private final double minTemperature;
    private final double maxTemperature;
    private final double minHumidity;
    private final double maxHumidity;
    private final TerrainClass terrainClass;
    private final double weight;
    private final double placementScale;
    private final boolean rare;
    private final Set<String> worldTypes;
    private final int priority;
    private final String profileKey;
    private final int minTerrainHeight;
    private final int maxTerrainHeight;
    private final int grassColor;
    private final int foliageColor;
    private final int waterColor;
    private final DescriptorProvenance provenance;
    private final Confidence confidence;
    private final boolean enabled;
    private final String stableKey;
    private final String normalizedKey;
    private final long placementSalt;

    private BiomeDescriptor(Builder builder) {
        this.biome = builder.biome;
        this.owner = builder.owner == null || builder.owner.isEmpty() ? "unknown" : builder.owner;
        this.key = builder.key == null || builder.key.isEmpty() ? canonicalKey(this.owner, biome) : builder.key;
        this.roles = EnumSet.noneOf(BiomeRole.class);
        this.roles.addAll(builder.roles);
        if (this.roles.isEmpty()) {
            this.roles.add(BiomeRole.LAND);
        }
        this.minTemperatureBand = ClimateBands
            .clampBand(Math.min(builder.minTemperatureBand, builder.maxTemperatureBand));
        this.maxTemperatureBand = ClimateBands
            .clampBand(Math.max(builder.minTemperatureBand, builder.maxTemperatureBand));
        this.minTemperature = Math.min(builder.minTemperature, builder.maxTemperature);
        this.maxTemperature = Math.max(builder.minTemperature, builder.maxTemperature);
        this.minHumidity = Math.max(-1.0D, Math.min(builder.minHumidity, builder.maxHumidity));
        this.maxHumidity = Math.min(1.0D, Math.max(builder.minHumidity, builder.maxHumidity));
        this.terrainClass = builder.terrainClass != null ? builder.terrainClass
            : classifyTerrain(biome, primaryRole(this.roles));
        this.weight = Math.max(0.0D, builder.weight);
        this.placementScale = Math.max(0.25D, Math.min(4.0D, builder.placementScale));
        this.rare = builder.rare;
        this.worldTypes = Collections.unmodifiableSet(new LinkedHashSet<String>(builder.worldTypes));
        this.priority = builder.priority;
        this.profileKey = builder.profileKey == null ? "" : builder.profileKey;
        this.minTerrainHeight = Math
            .max(0, Math.min(255, Math.min(builder.minTerrainHeight, builder.maxTerrainHeight)));
        this.maxTerrainHeight = Math
            .max(0, Math.min(255, Math.max(builder.minTerrainHeight, builder.maxTerrainHeight)));
        this.grassColor = normalizeColor(builder.grassColor);
        this.foliageColor = normalizeColor(builder.foliageColor);
        this.waterColor = normalizeColor(builder.waterColor);
        this.provenance = builder.provenance == null ? DescriptorProvenance.API : builder.provenance;
        this.confidence = builder.confidence == null ? Confidence.HIGH : builder.confidence;
        this.enabled = builder.enabled;
        String biomeName = biome == null || biome.biomeName == null ? "" : biome.biomeName;
        this.stableKey = this.key + "|" + biomeName + "|" + (biome == null ? -1 : biome.biomeID);
        this.normalizedKey = this.key.toLowerCase(Locale.ROOT);
        this.placementSalt = computePlacementSalt(this.normalizedKey + "|" + biomeName);
    }

    public static Builder builder(BiomeGenBase biome, String owner) {
        return new Builder(biome, owner);
    }

    public static Builder builder(BiomeGenBase biome) {
        return new Builder(biome, "unknown");
    }

    public Builder toBuilder() {
        return new Builder(this);
    }

    public static String canonicalKey(String owner, BiomeGenBase biome) {
        String namespace = owner == null || owner.isEmpty() ? "unknown"
            : owner.trim()
                .toLowerCase(Locale.ROOT);
        String name = biome == null || biome.biomeName == null ? "biome" : biome.biomeName;
        StringBuilder slug = new StringBuilder(name.length());
        boolean lastUnderscore = false;
        for (int i = 0; i < name.length(); i++) {
            char c = Character.toLowerCase(name.charAt(i));
            if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')) {
                slug.append(c);
                lastUnderscore = false;
            } else if (!lastUnderscore && slug.length() > 0) {
                slug.append('_');
                lastUnderscore = true;
            }
        }
        while (slug.length() > 0 && slug.charAt(slug.length() - 1) == '_') {
            slug.setLength(slug.length() - 1);
        }
        if (slug.length() == 0) {
            slug.append("biome");
        }
        return namespace + ":" + slug;
    }

    /** Classifies a biome into WCC's limited terrain classes. */
    public static TerrainClass classifyTerrain(BiomeGenBase biome, BiomeRole role) {
        if (role == BiomeRole.DEEP_OCEAN) {
            return TerrainClass.DEEP_OCEAN;
        }
        if (role == BiomeRole.OCEAN) {
            return TerrainClass.OCEAN;
        }
        if (role == BiomeRole.RIVER || role == BiomeRole.COAST) {
            return TerrainClass.SHORE;
        }
        if (biome == null) {
            return TerrainClass.PLAINS;
        }
        float root = biome.rootHeight;
        float variation = biome.heightVariation;
        if (root >= 0.65F || variation >= 0.45F) {
            return TerrainClass.MOUNTAINS;
        }
        if (root >= 0.35F || variation >= 0.25F) {
            return TerrainClass.HILLS;
        }
        if (root <= -0.35F) {
            return TerrainClass.SHORE;
        }
        return TerrainClass.PLAINS;
    }

    private static BiomeRole primaryRole(Set<BiomeRole> roles) {
        if (roles.contains(BiomeRole.LAND)) {
            return BiomeRole.LAND;
        }
        if (roles.contains(BiomeRole.DEEP_OCEAN)) {
            return BiomeRole.DEEP_OCEAN;
        }
        if (roles.contains(BiomeRole.OCEAN)) {
            return BiomeRole.OCEAN;
        }
        return roles.contains(BiomeRole.RIVER) ? BiomeRole.RIVER : BiomeRole.COAST;
    }

    private static int normalizeColor(int rgb) {
        return rgb < 0 ? -1 : (rgb & 0xFFFFFF);
    }

    private static long computePlacementSalt(String value) {
        long h = 0xCBF29CE484222325L;
        for (int i = 0; i < value.length(); i++) {
            h ^= value.charAt(i);
            h *= 0x100000001B3L;
        }
        return h == 0L ? 1L : h;
    }

    public BiomeGenBase getBiome() {
        return biome;
    }

    public String getOwner() {
        return owner;
    }

    public String getKey() {
        return key;
    }

    public String getNormalizedKey() {
        return normalizedKey;
    }

    public String getStableKey() {
        return stableKey;
    }

    public Set<BiomeRole> getRoles() {
        return Collections.unmodifiableSet(roles);
    }

    public BiomeRole getPrimaryRole() {
        return primaryRole(roles);
    }

    public int getMinTemperatureBand() {
        return minTemperatureBand;
    }

    public int getMaxTemperatureBand() {
        return maxTemperatureBand;
    }

    public double getMinTemperature() {
        return minTemperature;
    }

    public double getMaxTemperature() {
        return maxTemperature;
    }

    public double getMinHumidity() {
        return minHumidity;
    }

    public double getMaxHumidity() {
        return maxHumidity;
    }

    public TerrainClass getTerrainClass() {
        return terrainClass;
    }

    public double getWeight() {
        return weight;
    }

    public double getPlacementScale() {
        return placementScale;
    }

    public boolean isRare() {
        return rare;
    }

    public Set<String> getWorldTypes() {
        return worldTypes;
    }

    public int getPriority() {
        return priority;
    }

    /** Legacy optional world-type profile key (used by RWG adapters); empty for ordinary descriptors. */
    public String getProfileKey() {
        return profileKey;
    }

    /** Legacy optional biome terrain-height window, inclusive; defaults to 0..255. */
    public int getMinTerrainHeight() {
        return minTerrainHeight;
    }

    public int getMaxTerrainHeight() {
        return maxTerrainHeight;
    }

    /** Legacy alias for {@link #getOwner()}. */
    public String getModId() {
        return owner;
    }

    /** Legacy stable key format used by older preview/color registry sorting. */
    public String stableKey() {
        return (biome == null ? 0 : biome.biomeID) + ":"
            + (biome == null ? "" : biome.biomeName)
            + ":"
            + owner
            + ":"
            + profileKey;
    }

    public int getGrassColor() {
        return grassColor;
    }

    public int getFoliageColor() {
        return foliageColor;
    }

    public int getWaterColor() {
        return waterColor;
    }

    public DescriptorProvenance getProvenance() {
        return provenance;
    }

    public Confidence getConfidence() {
        return confidence;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public long getPlacementSalt() {
        return placementSalt;
    }

    public boolean availableFor(String worldTypeId) {
        return worldTypes.isEmpty() || worldTypeId == null || worldTypes.contains(worldTypeId);
    }

    public boolean hasRole(BiomeRole role) {
        return role != null && roles.contains(role);
    }

    @Override
    public String toString() {
        return "BiomeDescriptor{" + key
            + ", biome="
            + (biome == null ? "null" : biome.biomeName + "#" + biome.biomeID)
            + ", roles="
            + roles
            + ", bands="
            + minTemperatureBand
            + ".."
            + maxTemperatureBand
            + ", class="
            + terrainClass
            + ", provenance="
            + provenance
            + '}';
    }

    public static final class Builder {

        private final BiomeGenBase biome;
        private final String owner;
        private String key;
        private final EnumSet<BiomeRole> roles = EnumSet.noneOf(BiomeRole.class);
        private int minTemperatureBand = ClimateBands.BAND_FROZEN;
        private int maxTemperatureBand = ClimateBands.BAND_HOT;
        private double minTemperature = -2.0D;
        private double maxTemperature = 2.0D;
        private double minHumidity = -1.0D;
        private double maxHumidity = 1.0D;
        private TerrainClass terrainClass;
        private double weight = 1.0D;
        private double placementScale = 1.0D;
        private boolean rare;
        private final Set<String> worldTypes = new LinkedHashSet<String>();
        private int priority;
        private String profileKey = "";
        private int minTerrainHeight = 0;
        private int maxTerrainHeight = 255;
        private int grassColor = -1;
        private int foliageColor = -1;
        private int waterColor = -1;
        private DescriptorProvenance provenance = DescriptorProvenance.API;
        private Confidence confidence = Confidence.HIGH;
        private boolean enabled = true;

        public Builder(BiomeGenBase biome, String owner) {
            if (biome == null) {
                throw new IllegalArgumentException("biome must not be null");
            }
            this.biome = biome;
            this.owner = owner;
            this.roles.add(BiomeRole.LAND);
        }

        public Builder(BiomeDescriptor base) {
            this.biome = base.biome;
            this.owner = base.owner;
            this.key = base.key;
            this.roles.addAll(base.roles);
            this.minTemperatureBand = base.minTemperatureBand;
            this.maxTemperatureBand = base.maxTemperatureBand;
            this.minTemperature = base.minTemperature;
            this.maxTemperature = base.maxTemperature;
            this.minHumidity = base.minHumidity;
            this.maxHumidity = base.maxHumidity;
            this.terrainClass = base.terrainClass;
            this.weight = base.weight;
            this.placementScale = base.placementScale;
            this.rare = base.rare;
            this.worldTypes.addAll(base.worldTypes);
            this.priority = base.priority;
            this.profileKey = base.profileKey;
            this.minTerrainHeight = base.minTerrainHeight;
            this.maxTerrainHeight = base.maxTerrainHeight;
            this.grassColor = base.grassColor;
            this.foliageColor = base.foliageColor;
            this.waterColor = base.waterColor;
            this.provenance = base.provenance;
            this.confidence = base.confidence;
            this.enabled = base.enabled;
        }

        public Builder key(String key) {
            this.key = key;
            return this;
        }

        public Builder roles(BiomeRole... newRoles) {
            this.roles.clear();
            if (newRoles != null) {
                for (BiomeRole role : newRoles) {
                    if (role != null) {
                        this.roles.add(role);
                    }
                }
            }
            if (this.roles.isEmpty()) {
                this.roles.add(BiomeRole.LAND);
            }
            return this;
        }

        public Builder role(BiomeRole role) {
            if (role != null) {
                this.roles.add(role);
            }
            return this;
        }

        /** Inclusive temperature band range, 0 (FROZEN) through 4 (HOT). */
        public Builder temperatureBands(int minBand, int maxBand) {
            int low = ClimateBands.clampBand(Math.min(minBand, maxBand));
            int high = ClimateBands.clampBand(Math.max(minBand, maxBand));
            this.minTemperatureBand = low;
            this.maxTemperatureBand = high;
            return this;
        }

        public Builder temperatureBands(int... bands) {
            if (bands != null && bands.length > 0) {
                int min = ClimateBands.BAND_HOT;
                int max = ClimateBands.BAND_FROZEN;
                for (int band : bands) {
                    int clamped = ClimateBands.clampBand(band);
                    if (clamped < min) {
                        min = clamped;
                    }
                    if (clamped > max) {
                        max = clamped;
                    }
                }
                return temperatureBands(min, max);
            }
            return this;
        }

        public Builder temperatureBand(int band) {
            return temperatureBands(band, band);
        }

        /** Raw WCC climate temperature range [-1, 1] for optional sub-band edges. */
        public Builder temperatureRange(double min, double max) {
            this.minTemperature = Math.max(-2.0D, Math.min(min, max));
            this.maxTemperature = Math.min(2.0D, Math.max(min, max));
            return this;
        }

        public Builder humidity(double min, double max) {
            this.minHumidity = Math.max(-1.0D, Math.min(min, max));
            this.maxHumidity = Math.min(1.0D, Math.max(min, max));
            return this;
        }

        public Builder terrainClass(TerrainClass terrainClass) {
            this.terrainClass = terrainClass;
            return this;
        }

        public Builder weight(double weight) {
            this.weight = Math.max(0.0D, weight);
            return this;
        }

        public Builder placementScale(double scale) {
            this.placementScale = Math.max(0.25D, Math.min(4.0D, scale));
            return this;
        }

        public Builder rare(boolean rare) {
            this.rare = rare;
            return this;
        }

        public Builder rare() {
            this.rare = true;
            return this;
        }

        public Builder worldTypes(String... ids) {
            this.worldTypes.clear();
            if (ids != null) {
                for (String id : ids) {
                    if (id != null && !id.trim()
                        .isEmpty()) {
                        this.worldTypes.add(id.trim());
                    }
                }
            }
            return this;
        }

        public Builder priority(int priority) {
            this.priority = priority;
            return this;
        }

        /** Legacy optional world-type profile key (RWG uses this to map shared display biomes to terrain profiles). */
        public Builder profile(String profileKey) {
            this.profileKey = profileKey == null ? "" : profileKey;
            return this;
        }

        /** Legacy optional terrain-height window in block Y, inclusive; clamped to 0..255. */
        public Builder terrainHeight(int minY, int maxY) {
            this.minTerrainHeight = Math.max(0, Math.min(255, Math.min(minY, maxY)));
            this.maxTerrainHeight = Math.max(0, Math.min(255, Math.max(minY, maxY)));
            return this;
        }

        public Builder grassColor(int rgb) {
            this.grassColor = rgb;
            return this;
        }

        public Builder foliageColor(int rgb) {
            this.foliageColor = rgb;
            return this;
        }

        public Builder waterColor(int rgb) {
            this.waterColor = rgb;
            return this;
        }

        public Builder provenance(DescriptorProvenance provenance) {
            this.provenance = provenance;
            return this;
        }

        public Builder confidence(Confidence confidence) {
            this.confidence = confidence;
            return this;
        }

        public Builder enabled(boolean enabled) {
            this.enabled = enabled;
            return this;
        }

        public Builder widenForConfidence(Confidence target) {
            if (target == null) {
                return this;
            }
            this.confidence = target;
            int widening = target.getBandWidening();
            this.minTemperatureBand = ClimateBands.clampBand(this.minTemperatureBand - widening);
            this.maxTemperatureBand = ClimateBands.clampBand(this.maxTemperatureBand + widening);
            double humidityWidening = target.getHumidityWidening();
            this.minHumidity = Math.max(-1.0D, this.minHumidity - humidityWidening);
            this.maxHumidity = Math.min(1.0D, this.maxHumidity + humidityWidening);
            this.weight *= target.getWeightFactor();
            return this;
        }

        public Builder worldTypeList(Iterable<String> ids) {
            this.worldTypes.clear();
            if (ids != null) {
                for (String id : ids) {
                    if (id != null && !id.trim()
                        .isEmpty()) {
                        this.worldTypes.add(id.trim());
                    }
                }
            }
            return this;
        }

        public BiomeDescriptor build() {
            return new BiomeDescriptor(this);
        }
    }

    static Set<String> asSet(String... values) {
        return new LinkedHashSet<String>(Arrays.asList(values));
    }
}
