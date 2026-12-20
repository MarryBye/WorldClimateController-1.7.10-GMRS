package com.marrybye.worldclimatecontroller.core;

/**
 * Canonical WCC temperature and humidity band definitions.
 *
 * <p>
 * This class belongs to layer 1 (core) and intentionally has no Minecraft or Forge imports. All calculations use
 * double precision so the band boundaries are identical on every JVM.
 */
public final class ClimateBands {

    public static final int BAND_FROZEN = 0;
    public static final int BAND_COLD = 1;
    public static final int BAND_TEMPERATE = 2;
    public static final int BAND_WARM = 3;
    public static final int BAND_HOT = 4;
    public static final int BAND_COUNT = 5;

    /** WCC temperature thresholds for the raw climate parameter [-1, 1]. */
    public static final double TEMP_FROZEN_MAX = -0.45D;
    public static final double TEMP_COLD_MAX = -0.15D;
    public static final double TEMP_TEMPERATE_MAX = 0.20D;
    public static final double TEMP_WARM_MAX = 0.55D;

    /** WCC humidity thresholds for the raw humidity parameter [-1, 1]. */
    public static final double HUM_0_MAX = -0.35D;
    public static final double HUM_1_MAX = -0.10D;
    public static final double HUM_2_MAX = 0.10D;
    public static final double HUM_3_MAX = 0.30D;

    /** Effective WCC temperature at or below which WCC's snow API reports snow. */
    public static final double SNOW_TEMPERATURE_MAX = -0.30D;
    /** Effective WCC temperature at or below which WCC freezes surface water in WRAP/NATIVE mode. */
    public static final double FREEZE_TEMPERATURE_MAX = -0.45D;

    private ClimateBands() {}

    public static int temperatureBand(double temperature) {
        if (temperature < TEMP_FROZEN_MAX) return BAND_FROZEN;
        if (temperature < TEMP_COLD_MAX) return BAND_COLD;
        if (temperature < TEMP_TEMPERATE_MAX) return BAND_TEMPERATE;
        if (temperature < TEMP_WARM_MAX) return BAND_WARM;
        return BAND_HOT;
    }

    public static int humidityBand(double humidity) {
        if (humidity < HUM_0_MAX) return 0;
        if (humidity < HUM_1_MAX) return 1;
        if (humidity < HUM_2_MAX) return 2;
        if (humidity < HUM_3_MAX) return 3;
        return 4;
    }

    public static String bandName(int band) {
        switch (band) {
            case BAND_FROZEN:
                return "FROZEN";
            case BAND_COLD:
                return "COLD";
            case BAND_TEMPERATE:
                return "TEMPERATE";
            case BAND_WARM:
                return "WARM";
            case BAND_HOT:
                return "HOT";
            default:
                return "UNKNOWN";
        }
    }

    public static int bandFromName(String name) {
        if (name == null) {
            return -1;
        }
        String normalized = name.trim()
            .toUpperCase(java.util.Locale.ROOT);
        for (int band = 0; band < BAND_COUNT; band++) {
            if (bandName(band).equals(normalized)) {
                return band;
            }
        }
        return -1;
    }

    public static double[] bandRange(int band) {
        switch (band) {
            case BAND_FROZEN:
                return new double[] { -1.0D, TEMP_FROZEN_MAX };
            case BAND_COLD:
                return new double[] { TEMP_FROZEN_MAX, TEMP_COLD_MAX };
            case BAND_TEMPERATE:
                return new double[] { TEMP_COLD_MAX, TEMP_TEMPERATE_MAX };
            case BAND_WARM:
                return new double[] { TEMP_TEMPERATE_MAX, TEMP_WARM_MAX };
            default:
                return new double[] { TEMP_WARM_MAX, 1.0D };
        }
    }

    public static double lowerBound(int band) {
        return bandRange(clampBand(band))[0];
    }

    public static double upperBound(int band) {
        return bandRange(clampBand(band))[1];
    }

    public static int clampBand(int band) {
        return band < BAND_FROZEN ? BAND_FROZEN : (band > BAND_HOT ? BAND_HOT : band);
    }
}
