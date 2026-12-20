package com.marrybye.worldclimatecontroller.api;

/**
 * Canonical temperature and humidity band definitions used by WCC and legacy consumers.
 *
 * <p>
 * Public constants remain {@code float} for binary/source compatibility with mods compiled against older WCC
 * releases; the double overloads use the same thresholds as
 * {@link com.marrybye.worldclimatecontroller.core.ClimateBands}.
 */
public final class ClimateBands {

    public static final int BAND_FROZEN = 0;
    public static final int BAND_COLD = 1;
    public static final int BAND_TEMPERATE = 2;
    public static final int BAND_WARM = 3;
    public static final int BAND_HOT = 4;
    public static final int BAND_COUNT = 5;

    // 26.4 OverworldBiomeBuilder temperature thresholds for the raw climate parameter [-1, 1].
    public static final float TEMP_FROZEN_MAX = -0.45F;
    public static final float TEMP_COLD_MAX = -0.15F;
    public static final float TEMP_TEMPERATE_MAX = 0.20F;
    public static final float TEMP_WARM_MAX = 0.55F;

    // 26.4 OverworldBiomeBuilder humidity thresholds.
    public static final float HUM_0_MAX = -0.35F;
    public static final float HUM_1_MAX = -0.10F;
    public static final float HUM_2_MAX = 0.10F;
    public static final float HUM_3_MAX = 0.30F;

    /** Effective raw temperature at or below which WCC places snow. */
    public static final float SNOW_TEMPERATURE_MAX = -0.30F;
    /** Effective raw temperature at or below which WCC freezes surface water. */
    public static final float FREEZE_TEMPERATURE_MAX = -0.45F;

    private ClimateBands() {}

    public static int temperatureBand(float temperature) {
        if (temperature < TEMP_FROZEN_MAX) return BAND_FROZEN;
        if (temperature < TEMP_COLD_MAX) return BAND_COLD;
        if (temperature < TEMP_TEMPERATE_MAX) return BAND_TEMPERATE;
        if (temperature < TEMP_WARM_MAX) return BAND_WARM;
        return BAND_HOT;
    }

    public static int temperatureBand(double temperature) {
        if (temperature < com.marrybye.worldclimatecontroller.core.ClimateBands.TEMP_FROZEN_MAX) return BAND_FROZEN;
        if (temperature < com.marrybye.worldclimatecontroller.core.ClimateBands.TEMP_COLD_MAX) return BAND_COLD;
        if (temperature < com.marrybye.worldclimatecontroller.core.ClimateBands.TEMP_TEMPERATE_MAX)
            return BAND_TEMPERATE;
        if (temperature < com.marrybye.worldclimatecontroller.core.ClimateBands.TEMP_WARM_MAX) return BAND_WARM;
        return BAND_HOT;
    }

    public static int humidityBand(float humidity) {
        if (humidity < HUM_0_MAX) return 0;
        if (humidity < HUM_1_MAX) return 1;
        if (humidity < HUM_2_MAX) return 2;
        if (humidity < HUM_3_MAX) return 3;
        return 4;
    }

    public static int humidityBand(double humidity) {
        if (humidity < com.marrybye.worldclimatecontroller.core.ClimateBands.HUM_0_MAX) return 0;
        if (humidity < com.marrybye.worldclimatecontroller.core.ClimateBands.HUM_1_MAX) return 1;
        if (humidity < com.marrybye.worldclimatecontroller.core.ClimateBands.HUM_2_MAX) return 2;
        if (humidity < com.marrybye.worldclimatecontroller.core.ClimateBands.HUM_3_MAX) return 3;
        return 4;
    }

    public static String bandName(int band) {
        switch (band) {
            case BAND_FROZEN:
                return "Frozen";
            case BAND_COLD:
                return "Cold";
            case BAND_TEMPERATE:
                return "Temperate";
            case BAND_WARM:
                return "Warm";
            default:
                return "Hot";
        }
    }

    public static int bandFromName(String name) {
        if (name == null) {
            return -1;
        }
        String normalized = name.trim()
            .toUpperCase(java.util.Locale.ROOT);
        for (int band = 0; band < BAND_COUNT; band++) {
            if (bandName(band).toUpperCase(java.util.Locale.ROOT)
                .equals(normalized)) {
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
