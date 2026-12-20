package com.marrybye.worldclimatecontroller.core;

/**
 * Immutable world-generation climate parameters saved in world data.
 *
 * <p>
 * {@link #algorithmVersion} lets old worlds keep generating with the climate formula they were created with even after
 * the mod updates. The value is stored in world data and never read from the client configuration.
 */
public final class ClimateParams {

    /** Current climate algorithm version. Change only together with adding a new branch in {@link ClimateMap}. */
    public static final int CURRENT_ALGORITHM_VERSION = 1;

    public static final int MIN_CLIMATE_VARIATION = 0;
    public static final int MAX_CLIMATE_VARIATION = 100;
    public static final int DEFAULT_CLIMATE_VARIATION = 25;

    private final int algorithmVersion;
    private final int climateVariation;

    public ClimateParams(int algorithmVersion, int climateVariation) {
        this.algorithmVersion = algorithmVersion <= 0 ? CURRENT_ALGORITHM_VERSION : algorithmVersion;
        this.climateVariation = clampVariation(climateVariation);
    }

    public ClimateParams(int climateVariation) {
        this(CURRENT_ALGORITHM_VERSION, climateVariation);
    }

    public static ClimateParams defaults() {
        return new ClimateParams(CURRENT_ALGORITHM_VERSION, DEFAULT_CLIMATE_VARIATION);
    }

    public static int clampVariation(int variation) {
        return variation < MIN_CLIMATE_VARIATION ? MIN_CLIMATE_VARIATION
            : (variation > MAX_CLIMATE_VARIATION ? MAX_CLIMATE_VARIATION : variation);
    }

    public int getAlgorithmVersion() {
        return algorithmVersion;
    }

    public int getClimateVariation() {
        return climateVariation;
    }

    public ClimateParams withVariation(int variation) {
        return new ClimateParams(algorithmVersion, variation);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof ClimateParams)) {
            return false;
        }
        ClimateParams params = (ClimateParams) other;
        return algorithmVersion == params.algorithmVersion && climateVariation == params.climateVariation;
    }

    @Override
    public int hashCode() {
        return 31 * algorithmVersion + climateVariation;
    }

    @Override
    public String toString() {
        return "ClimateParams{algorithmVersion=" + algorithmVersion + ", climateVariation=" + climateVariation + '}';
    }
}
