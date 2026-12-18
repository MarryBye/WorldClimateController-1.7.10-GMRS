package com.marrybye.worldclimatecontroller.api;

/** Immutable climate query result at one block column. */
public final class ClimateSample {

    private final int blockX;
    private final int blockZ;
    private final float temperature;
    private final float humidity;
    private final int temperatureBand;
    private final int humidityBand;

    public ClimateSample(int blockX, int blockZ, float temperature, float humidity) {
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

    /** Raw 26.4 climate temperature parameter in roughly [-1, 1]. */
    public float getTemperature() {
        return temperature;
    }

    /** Raw 26.4 climate humidity parameter in roughly [-1, 1]. */
    public float getHumidity() {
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
