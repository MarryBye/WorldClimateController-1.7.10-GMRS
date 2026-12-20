package com.marrybye.worldclimatecontroller.core;

/** Immutable climate query result at one block column. Core layer, no Minecraft imports. */
public final class ClimateSample {

    private final int blockX;
    private final int blockZ;
    private final double temperature;
    private final double humidity;
    private final int temperatureBand;
    private final int humidityBand;

    public ClimateSample(int blockX, int blockZ, double temperature, double humidity) {
        this.blockX = blockX;
        this.blockZ = blockZ;
        this.temperature = temperature;
        this.humidity = humidity;
        this.temperatureBand = ClimateBands.temperatureBand(temperature);
        this.humidityBand = ClimateBands.humidityBand(humidity);
    }

    public int getBlockX() {
        return blockX;
    }

    public int getBlockZ() {
        return blockZ;
    }

    /** Raw banded climate temperature parameter in [-1, 1]. */
    public double getTemperature() {
        return temperature;
    }

    /** Raw broad humidity parameter in [-1, 1]. */
    public double getHumidity() {
        return humidity;
    }

    public int getTemperatureBand() {
        return temperatureBand;
    }

    public int getHumidityBand() {
        return humidityBand;
    }

    public String getTemperatureBandName() {
        return ClimateBands.bandName(temperatureBand);
    }
}
