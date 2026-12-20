package com.marrybye.worldclimatecontroller.core;

/**
 * Neighbourhood rules for the climate map.
 *
 * <p>
 * The banded climate model is continuous, so neighbouring columns may differ by at most one temperature band. Any
 * larger jump is a generation bug and is reported by the audit instead of being hidden by clamping. The rules also
 * expose the allowed transition graph used by tests and the selector.
 */
public final class ClimateRules {

    /** Maximum allowed absolute temperature-band difference between adjacent sampled columns. */
    public static final int MAX_NEIGHBOUR_TEMPERATURE_BAND_DELTA = 1;

    private ClimateRules() {}

    public static boolean canTemperatureBandsNeighbour(int bandA, int bandB) {
        return Math.abs(ClimateBands.clampBand(bandA) - ClimateBands.clampBand(bandB))
            <= MAX_NEIGHBOUR_TEMPERATURE_BAND_DELTA;
    }

    /**
     * Returns whether a direct transition between two temperature bands is allowed. Direct frozen-to-hot and
     * frozen-to-warm or cold-to-hot transitions are forbidden; they must pass through the intermediate belt.
     */
    public static boolean isForbiddenTemperatureTransition(int bandA, int bandB) {
        return !canTemperatureBandsNeighbour(bandA, bandB);
    }

    /** Smallest number of intermediate bands between two bands (0 when equal). */
    public static int transitionDistance(int bandA, int bandB) {
        return Math.abs(ClimateBands.clampBand(bandA) - ClimateBands.clampBand(bandB));
    }

    /**
     * Maps vanilla's biome temperature scale (0..2, snow threshold 0.15) to WCC's [-1, 1] scale so that the vanilla
     * snow threshold 0.15 corresponds to WCC's snow threshold -0.30. Used only by the PASSIVE mode API.
     */
    public static double vanillaBiomeTemperatureToWcc(double vanillaTemperature) {
        double value = vanillaTemperature * 0.7027027027027027D - 0.40540540540540543D;
        return value < -1.0D ? -1.0D : (value > 1.0D ? 1.0D : value);
    }

    /** Maps vanilla biome rainfall [0, 1] to WCC humidity [-1, 1] for PASSIVE mode API queries. */
    public static double vanillaRainfallToHumidity(double rainfall) {
        double value = rainfall * 2.0D - 1.0D;
        return value < -1.0D ? -1.0D : (value > 1.0D ? 1.0D : value);
    }
}
