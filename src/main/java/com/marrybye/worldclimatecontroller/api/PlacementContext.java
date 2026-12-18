package com.marrybye.worldclimatecontroller.api;

/** Complete context a world type gives WCC when asking which biome belongs at a column. */
public final class PlacementContext {

    public static final int UNKNOWN_HEIGHT = Integer.MIN_VALUE;

    private final long seed;
    private final String worldTypeId;
    private final BiomeRole role;
    private final int blockX;
    private final int blockZ;
    private final float temperature;
    private final float humidity;
    private final int temperatureBand;
    private final int humidityBand;
    private final int terrainHeight;
    private final float placementVariation;
    private int regionX;
    private int regionZ;
    private boolean regionAnchored;

    public PlacementContext(long seed, String worldTypeId, BiomeRole role, int blockX, int blockZ, float temperature,
        float humidity, int terrainHeight) {
        this(
            seed,
            worldTypeId,
            role,
            blockX,
            blockZ,
            temperature,
            humidity,
            WorldClimate.placementVariationForSeed(seed, blockX, blockZ),
            terrainHeight);
    }

    public PlacementContext(long seed, String worldTypeId, BiomeRole role, int blockX, int blockZ, int terrainHeight) {
        this(seed, worldTypeId, role, blockX, blockZ, WorldClimate.forSeed(seed), terrainHeight);
    }

    private PlacementContext(long seed, String worldTypeId, BiomeRole role, int blockX, int blockZ,
        WorldClimate climate, int terrainHeight) {
        this(
            seed,
            worldTypeId,
            role,
            blockX,
            blockZ,
            climate.getTemperature(blockX, blockZ),
            climate.getHumidity(blockX, blockZ),
            climate.getPlacementVariation(blockX, blockZ),
            terrainHeight);
    }

    private PlacementContext(long seed, String worldTypeId, BiomeRole role, int blockX, int blockZ, float temperature,
        float humidity, float placementVariation, int terrainHeight) {
        this.seed = seed;
        this.worldTypeId = worldTypeId == null ? "default" : worldTypeId;
        this.role = role == null ? BiomeRole.LAND : role;
        this.blockX = blockX;
        this.blockZ = blockZ;
        this.temperature = temperature;
        this.humidity = humidity;
        this.temperatureBand = ClimateBands.temperatureBand(temperature);
        this.humidityBand = ClimateBands.humidityBand(humidity);
        this.terrainHeight = terrainHeight;
        this.placementVariation = placementVariation;
        this.regionX = blockX >> 5;
        this.regionZ = blockZ >> 5;
    }

    /**
     * Anchors weighted selection to one deterministic cell (used for RWG island cells and island biome sites), so
     * every column of that cell selects the same biome regardless of its exact block position.
     */
    public PlacementContext setRegionCell(int regionX, int regionZ) {
        this.regionX = regionX;
        this.regionZ = regionZ;
        this.regionAnchored = true;
        return this;
    }

    public long getSeed() {
        return seed;
    }

    public String getWorldTypeId() {
        return worldTypeId;
    }

    public BiomeRole getRole() {
        return role;
    }

    public int getBlockX() {
        return blockX;
    }

    public int getBlockZ() {
        return blockZ;
    }

    public float getTemperature() {
        return temperature;
    }

    public float getHumidity() {
        return humidity;
    }

    public int getTemperatureBand() {
        return temperatureBand;
    }

    public int getHumidityBand() {
        return humidityBand;
    }

    public int getTerrainHeight() {
        return terrainHeight;
    }

    public boolean hasKnownTerrainHeight() {
        return terrainHeight != UNKNOWN_HEIGHT;
    }

    public float getPlacementVariation() {
        return placementVariation;
    }

    public int getRegionX() {
        return regionX;
    }

    public int getRegionZ() {
        return regionZ;
    }

    public boolean isRegionAnchored() {
        return regionAnchored;
    }
}
