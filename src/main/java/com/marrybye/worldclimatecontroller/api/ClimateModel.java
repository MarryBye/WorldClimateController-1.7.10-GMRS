package com.marrybye.worldclimatecontroller.api;

import java.util.Random;

/**
 * Overworld climate system ported from Minecraft 26.4 ({@code NoiseData}, {@code NoiseRouterData},
 * {@code OverworldBiomeBuilder}, and {@code Biome.TemperatureModifier.FROZEN}).
 *
 * <p>
 * Temperature and humidity are evaluated from continuous shifted double-Perlin noise fields shared across land,
 * coasts, rivers, and oceans. Because every surface region partitions the same ordered 5-band temperature scale
 * ({@code [-1.0, -0.45], [-0.45, -0.15], [-0.15, 0.20], [0.20, 0.55], [0.55, 1.0]}), adjacent continents and oceans
 * always share coherent temperatures and frozen biomes never border hot biomes.
 *
 * <p>
 * Instances are immutable after construction and safe to query from multiple threads concurrently.
 */
public final class ClimateModel {

    public static final int BAND_FROZEN = 0;
    public static final int BAND_COLD = 1;
    public static final int BAND_TEMPERATE = 2;
    public static final int BAND_WARM = 3;
    public static final int BAND_HOT = 4;

    // Canonical 26.4 OverworldBiomeBuilder temperature band thresholds.
    public static final float TEMP_FROZEN_MAX = -0.45F;
    public static final float TEMP_COLD_MAX = -0.15F;
    public static final float TEMP_TEMPERATE_MAX = 0.20F;
    public static final float TEMP_WARM_MAX = 0.55F;

    // Exact 26.4 OverworldBiomeBuilder.humidities thresholds.
    public static final float HUM_0_MAX = -0.35F;
    public static final float HUM_1_MAX = -0.10F;
    public static final float HUM_2_MAX = 0.10F;
    public static final float HUM_3_MAX = 0.30F;

    private final Simplex2D frozenLarge0;
    private final Simplex2D frozenLarge1;
    private final Simplex2D frozenLarge2;
    private final Simplex2D biomeInfoNoise;
    private final Simplex2D placementNoise;
    private final Simplex2D heightTemperatureNoise;
    private final double scaleMultiplier;
    /** Canonical climate map backing temperature/humidity queries (kept for legacy API compatibility). */
    private final com.marrybye.worldclimatecontroller.core.ClimateMap climateMap;

    public ClimateModel(long seed, int climateVariation) {
        this(
            seed,
            climateVariation,
            new com.marrybye.worldclimatecontroller.core.ClimateMap(
                seed,
                0,
                new com.marrybye.worldclimatecontroller.core.ClimateParams(
                    com.marrybye.worldclimatecontroller.core.ClimateParams.CURRENT_ALGORITHM_VERSION,
                    climateVariation)));
    }

    ClimateModel(long seed, int climateVariation, com.marrybye.worldclimatecontroller.core.ClimateMap climateMap) {
        this.climateMap = climateMap;
        // 26.4 Biome.FROZEN_TEMPERATURE_NOISE (octaves -2, -1, 0 -> freq 0.25, 0.5, 1.0) & BIOME_INFO_NOISE.
        this.frozenLarge0 = new Simplex2D(seed ^ 3456L);
        this.frozenLarge1 = new Simplex2D((seed ^ 3456L) + 1013904223L);
        this.frozenLarge2 = new Simplex2D((seed ^ 3456L) + 2027808446L);
        this.biomeInfoNoise = new Simplex2D(seed ^ 2345L);
        this.placementNoise = new Simplex2D(seed ^ 0x94D049BB133111EBL);
        // 26.4 Biome.TEMPERATURE_NOISE: SimplexNoise(new WorldgenRandom(new LegacyRandomSource(1234L)), true).
        this.heightTemperatureNoise = new Simplex2D(1234L, true);

        // oceanClimateVariation (0..100) scales the shared climate frequency smoothly from 1.0x (exact 26.4 scale)
        // up to 2.0x for smaller, more varied climate regions while keeping oceans and continents strictly aligned.
        int variation = Math.max(0, Math.min(100, climateVariation));
        this.scaleMultiplier = 1.0D + (variation / 100.0D);
    }

    /** Evaluates the canonical WCC temperature parameter (roughly [-1.0, 1.0]) at block coordinates. */
    public float getTemperature(int blockX, int blockZ) {
        return (float) climateMap.getTemperature(blockX, blockZ);
    }

    /** Evaluates the canonical WCC humidity parameter (roughly [-1.0, 1.0]) at block coordinates. */
    public float getHumidity(int blockX, int blockZ) {
        return (float) climateMap.getHumidity(blockX, blockZ);
    }

    /**
     * Smooth deterministic placement variation in {@code [0, 1]} used by weighted biome selection. It varies over
     * broad coherent regions (roughly the scale of an RWG continent biome) so weighted choices do not become a
     * 32-block checkerboard.
     */
    public float getPlacementVariation(int blockX, int blockZ) {
        double n = placementNoise.sample(blockX * 0.00125D * scaleMultiplier, blockZ * 0.00125D * scaleMultiplier);
        double t = 0.5D + 0.5D * n;
        return (float) (t < 0.0D ? 0.0D : (t > 1.0D ? 1.0D : t));
    }

    /**
     * 26.4 {@code Biome.TEMPERATURE_NOISE} term used by the height-adjusted temperature formula, in the units of
     * {@code v = TEMPERATURE_NOISE.get(x / 8, z / 8) * 8}.
     */
    public float getHeightTemperatureNoise(int blockX, int blockZ) {
        double x = (float) blockX / 8.0F;
        double z = (float) blockZ / 8.0F;
        return (float) heightTemperatureNoise.sample(x, z) * 8.0F;
    }

    /** Evaluates both temperature and humidity from one canonical climate map lookup. */
    public void sampleClimate(int blockX, int blockZ, float[] out) {
        double[] sample = new double[2];
        climateMap.sampleClimate(blockX, blockZ, sample);
        if (out != null && out.length >= 2) {
            out[0] = (float) sample[0];
            out[1] = (float) sample[1];
        }
    }

    public static String temperatureBandName(int band) {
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

    public static int temperatureBand(float temp) {
        if (temp < TEMP_FROZEN_MAX) return BAND_FROZEN;
        if (temp < TEMP_COLD_MAX) return BAND_COLD;
        if (temp < TEMP_TEMPERATE_MAX) return BAND_TEMPERATE;
        if (temp < TEMP_WARM_MAX) return BAND_WARM;
        return BAND_HOT;
    }

    public static int humidityBand(float hum) {
        if (hum < HUM_0_MAX) return 0;
        if (hum < HUM_1_MAX) return 1;
        if (hum < HUM_2_MAX) return 2;
        if (hum < HUM_3_MAX) return 3;
        return 4;
    }

    /**
     * Exact 26.4 {@code Biome.TemperatureModifier.FROZEN} open-water lead check: returns {@code true} when a Frozen
     * Ocean column sits inside a warm open-water channel (temperature 0.2F) rather than solid sea ice (0.0F).
     */
    public boolean isFrozenOceanOpenWater(int blockX, int blockZ) {
        double nx = blockX * 0.05D;
        double nz = blockZ * 0.05D;
        double large = (frozenLarge0.sample(nx * 0.25D, nz * 0.25D) * (4.0D / 7.0D)
            + frozenLarge1.sample(nx * 0.5D, nz * 0.5D) * (2.0D / 7.0D)
            + frozenLarge2.sample(nx, nz) * (1.0D / 7.0D)) * 7.0D;
        double edge = biomeInfoNoise.sample(blockX * 0.2D, blockZ * 0.2D);
        if (large + edge < 0.3D) {
            double small = biomeInfoNoise.sample(blockX * 0.09D, blockZ * 0.09D);
            return small < 0.8D;
        }
        return false;
    }

    /** Thread-safe 2D Simplex noise matching Minecraft's {@code SimplexNoise} for frozen ocean leads. */
    private static final class Simplex2D {

        private static final double SQRT_3 = Math.sqrt(3.0D);
        private static final double F2 = 0.5D * (SQRT_3 - 1.0D);
        private static final double G2 = (3.0D - SQRT_3) / 6.0D;
        private static final int[][] GRAD = { { 1, 1 }, { -1, 1 }, { 1, -1 }, { -1, -1 }, { 1, 0 }, { -1, 0 }, { 1, 0 },
            { -1, 0 }, { 0, 1 }, { 0, -1 }, { 0, 1 }, { 0, -1 } };

        private final int[] p = new int[512];
        private final double xo;
        private final double zo;

        Simplex2D(long seed) {
            Random rand = new Random(seed);
            this.xo = rand.nextDouble() * 256.0D;
            this.zo = rand.nextDouble() * 256.0D;
            initPermutations(rand);
        }

        /** Matches 26.4 {@code SimplexNoise(random, true)} when {@code discardNoiseOffset} is set. */
        Simplex2D(long seed, boolean discardNoiseOffset) {
            Random rand = new Random(seed);
            if (discardNoiseOffset) {
                // GradientNoise still samples X/Y/Z offsets before shuffling permutations.
                rand.nextDouble();
                rand.nextDouble();
                rand.nextDouble();
                this.xo = 0.0D;
                this.zo = 0.0D;
            } else {
                this.xo = rand.nextDouble() * 256.0D;
                this.zo = rand.nextDouble() * 256.0D;
            }
            initPermutations(rand);
        }

        private void initPermutations(Random rand) {
            int[] perm = new int[256];
            for (int i = 0; i < 256; i++) perm[i] = i;
            for (int i = 0; i < 256; i++) {
                int j = rand.nextInt(256 - i) + i;
                int tmp = perm[i];
                perm[i] = perm[j];
                perm[j] = tmp;
            }
            for (int i = 0; i < 512; i++) p[i] = perm[i & 255];
        }

        double sample(double xin, double zin) {
            double x = xin + xo;
            double z = zin + zo;
            double s = (x + z) * F2;
            int i = floor(x + s);
            int j = floor(z + s);
            double t = (i + j) * G2;
            double x0 = x - (i - t);
            double z0 = z - (j - t);
            int i1 = x0 > z0 ? 1 : 0;
            int j1 = x0 > z0 ? 0 : 1;
            double x1 = x0 - i1 + G2;
            double z1 = z0 - j1 + G2;
            double x2 = x0 - 1.0D + 2.0D * G2;
            double z2 = z0 - 1.0D + 2.0D * G2;

            int ii = i & 255;
            int jj = j & 255;
            double n0 = corner(p[ii + p[jj]] % 12, x0, z0);
            double n1 = corner(p[ii + i1 + p[jj + j1]] % 12, x1, z1);
            double n2 = corner(p[ii + 1 + p[jj + 1]] % 12, x2, z2);
            return 70.0D * (n0 + n1 + n2);
        }

        private static double corner(int gi, double x, double z) {
            double t = 0.5D - x * x - z * z;
            if (t < 0.0D) return 0.0D;
            t *= t;
            int[] g = GRAD[gi];
            return t * t * (g[0] * x + g[1] * z);
        }

        private static int floor(double v) {
            int i = (int) v;
            return v < i ? i - 1 : i;
        }
    }
}
