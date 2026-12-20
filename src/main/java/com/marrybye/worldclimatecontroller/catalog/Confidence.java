package com.marrybye.worldclimatecontroller.catalog;

/** Confidence of an automatic descriptor in the values inferred from the biome. */
public enum Confidence {

    LOW(0.5D),
    MEDIUM(0.8D),
    HIGH(1.0D);

    private final double weightFactor;

    Confidence(double weightFactor) {
        this.weightFactor = weightFactor;
    }

    public double getWeightFactor() {
        return weightFactor;
    }

    public int getBandWidening() {
        return this == LOW ? 1 : 0;
    }

    public double getHumidityWidening() {
        return this == LOW ? 0.25D : 0.0D;
    }
}
