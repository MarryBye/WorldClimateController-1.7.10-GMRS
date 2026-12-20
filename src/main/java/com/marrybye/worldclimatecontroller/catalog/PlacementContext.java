package com.marrybye.worldclimatecontroller.catalog;

import net.minecraft.world.biome.BiomeGenBase;

import com.marrybye.worldclimatecontroller.core.ClimateBands;

/** Complete input for one biome selection decision: climate, role, expected terrain class and world context. */
public final class PlacementContext {

    private final long seed;
    private final int dimensionId;
    private final String worldTypeId;
    private final BiomeRole role;
    private final TerrainClass terrainClass;
    private final int blockX;
    private final int blockZ;
    private final double temperature;
    private final double humidity;
    private final int temperatureBand;
    private final int humidityBand;
    private final BiomeGenBase vanillaSource;

    public PlacementContext(long seed, int dimensionId, String worldTypeId, BiomeRole role, TerrainClass terrainClass,
        int blockX, int blockZ, double temperature, double humidity, BiomeGenBase vanillaSource) {
        this.seed = seed;
        this.dimensionId = dimensionId;
        this.worldTypeId = worldTypeId == null ? "default" : worldTypeId;
        this.role = role == null ? BiomeRole.LAND : role;
        this.terrainClass = terrainClass == null ? TerrainClass.PLAINS : terrainClass;
        this.blockX = blockX;
        this.blockZ = blockZ;
        this.temperature = temperature;
        this.humidity = humidity;
        this.temperatureBand = ClimateBands.temperatureBand(temperature);
        this.humidityBand = ClimateBands.humidityBand(humidity);
        this.vanillaSource = vanillaSource;
    }

    public long getSeed() {
        return seed;
    }

    public int getDimensionId() {
        return dimensionId;
    }

    public String getWorldTypeId() {
        return worldTypeId;
    }

    public BiomeRole getRole() {
        return role;
    }

    public TerrainClass getTerrainClass() {
        return terrainClass;
    }

    public int getBlockX() {
        return blockX;
    }

    public int getBlockZ() {
        return blockZ;
    }

    public double getTemperature() {
        return temperature;
    }

    public double getHumidity() {
        return humidity;
    }

    public int getTemperatureBand() {
        return temperatureBand;
    }

    public int getHumidityBand() {
        return humidityBand;
    }

    public BiomeGenBase getVanillaSource() {
        return vanillaSource;
    }
}
