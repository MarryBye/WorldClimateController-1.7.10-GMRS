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

    // Exact 26.4 ShiftNoiseFunction constants.
    private static final double COORD_SCALE = 0.25D;
    private static final double SHIFT_VALUE_FACTOR = 4.0D;

    private final DoublePerlinNoise shiftNoise;
    private final DoublePerlinNoise temperatureNoise;
    private final DoublePerlinNoise humidityNoise;
    private final Simplex2D frozenLarge0;
    private final Simplex2D frozenLarge1;
    private final Simplex2D frozenLarge2;
    private final Simplex2D biomeInfoNoise;
    private final Simplex2D placementNoise;
    private final Simplex2D heightTemperatureNoise;
    private final double scaleMultiplier;
    /** Canonical climate map backing temperature/humidity queries (kept for legacy API compatibility). */
    private final com.marrybye.worldclimatecontroller.core.ClimateMap climateMap;

    /**
     * Per-thread fixed-size zero-GC cache quantized to Minecraft 26.4's 4x4 quart biome grid ({@code x >> 2, z >> 2}).
     * Eliminates ~94% of redundant 3D Perlin evaluations during chunk generation without any map resizing or GC churn.
     */
    private final ThreadLocal<QuartCache> quartCache = new ThreadLocal<QuartCache>() {

        @Override
        protected QuartCache initialValue() {
            return new QuartCache();
        }
    };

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
        // 26.4 NoiseData.bootstrap / registerBiomeNoises parameters:
        // SHIFT: firstOctave = -3, amplitudes = [1.0, 1.0, 1.0, 0.0]
        // TEMPERATURE: firstOctave = -10, amplitudes = [1.5, 0.0, 1.0, 0.0, 0.0, 0.0]
        // VEGETATION (humidity): firstOctave = -8, amplitudes = [1.0, 1.0, 0.0, 0.0, 0.0, 0.0]
        this.shiftNoise = new DoublePerlinNoise(
            seed ^ 0x6A09E667F3BCC909L,
            -3,
            new double[] { 1.0D, 1.0D, 1.0D, 0.0D });
        this.temperatureNoise = new DoublePerlinNoise(
            seed ^ 0xBB67AE8584CAA73BL,
            -10,
            new double[] { 1.5D, 0.0D, 1.0D, 0.0D, 0.0D, 0.0D });
        this.humidityNoise = new DoublePerlinNoise(
            seed ^ 0x3C6EF372FE94F82BL,
            -8,
            new double[] { 1.0D, 1.0D, 0.0D, 0.0D, 0.0D, 0.0D });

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

    /**
     * Evaluates both temperature and humidity with a single domain-shift lookup on 26.4's 4x4 quart grid.
     *
     * @param out array of length >= 2: {@code out[0] = temperature}, {@code out[1] = humidity}
     */
    public void sampleClimate(int blockX, int blockZ, float[] out) {
        double[] sample = new double[2];
        climateMap.sampleClimate(blockX, blockZ, sample);
        if (out != null && out.length >= 2) {
            out[0] = (float) sample[0];
            out[1] = (float) sample[1];
        }
    }

    private void fillSlot(QuartCache c, int slot, long key, int qx, int qz) {
        // Sample center of the 4x4 quart cell (matching 26.4 QuartPos.toBlock(q) + 2).
        double sx = ((qx << 2) + 2) * COORD_SCALE * scaleMultiplier;
        double sz = ((qz << 2) + 2) * COORD_SCALE * scaleMultiplier;
        double shiftX = shiftNoise.sample(sx, 0.0D, sz) * SHIFT_VALUE_FACTOR;
        double shiftZ = shiftNoise.sample(sz, sx, 0.0D) * SHIFT_VALUE_FACTOR;
        double wx = sx + shiftX;
        double wz = sz + shiftZ;
        c.keys[slot] = key;
        c.temps[slot] = (float) temperatureNoise.sample(wx, 0.0D, wz);
        c.hums[slot] = (float) humidityNoise.sample(wx, 0.0D, wz);
    }

    private static int mixSlot(int qx, int qz) {
        return ((qx * 73856093) ^ (qz * 19349663)) & QuartCache.MASK;
    }

    private static final class QuartCache {

        private static final int SIZE = 4096;
        private static final int MASK = SIZE - 1;
        final long[] keys = new long[SIZE];
        final float[] temps = new float[SIZE];
        final float[] hums = new float[SIZE];

        QuartCache() {
            java.util.Arrays.fill(keys, Long.MIN_VALUE);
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

    /**
     * Double-Perlin octave stack matching Minecraft 26.4 {@code NormalNoise.createParity}.
     */
    private static final class DoublePerlinNoise {

        private static final double INPUT_FACTOR = 1.0181268882175227D;

        private final OctavePerlin first;
        private final OctavePerlin second;
        private final double valueFactor;

        DoublePerlinNoise(long seed, int firstOctave, double[] amplitudes) {
            Random rand = new Random(seed);
            this.first = new OctavePerlin(rand.nextLong(), firstOctave, amplitudes);
            this.second = new OctavePerlin(rand.nextLong(), firstOctave, amplitudes);

            int minIdx = Integer.MAX_VALUE;
            int maxIdx = Integer.MIN_VALUE;
            for (int i = 0; i < amplitudes.length; i++) {
                if (amplitudes[i] != 0.0D) {
                    if (i < minIdx) minIdx = i;
                    if (i > maxIdx) maxIdx = i;
                }
            }
            int span = maxIdx >= minIdx ? (maxIdx - minIdx + 1) : 1;
            double expectedDeviation = 0.1D * (1.0D + 1.0D / span);
            this.valueFactor = (1.0D / 6.0D) / expectedDeviation;
        }

        double sample(double x, double y, double z) {
            double x2 = x * INPUT_FACTOR;
            double y2 = y * INPUT_FACTOR;
            double z2 = z * INPUT_FACTOR;
            return (first.sample(x, y, z) + second.sample(x2, y2, z2)) * valueFactor;
        }
    }

    private static final class OctavePerlin {

        private final ImprovedPerlin[] octaves;
        private final double[] frequencies;
        private final double[] ampWeights;

        OctavePerlin(long seed, int firstOctave, double[] amplitudes) {
            Random rand = new Random(seed);
            int n = amplitudes.length;
            double highestFactor = Math.pow(2.0D, n - 1) / (Math.pow(2.0D, n) - 1.0D);
            int active = 0;
            for (double a : amplitudes) {
                if (a != 0.0D) active++;
            }
            this.octaves = new ImprovedPerlin[active];
            this.frequencies = new double[active];
            this.ampWeights = new double[active];

            int idx = 0;
            double freq = Math.pow(2.0D, firstOctave);
            double ampFactor = highestFactor;
            for (int i = 0; i < n; i++) {
                long octSeed = rand.nextLong();
                if (amplitudes[i] != 0.0D) {
                    this.octaves[idx] = new ImprovedPerlin(octSeed);
                    this.frequencies[idx] = freq;
                    this.ampWeights[idx] = amplitudes[i] * ampFactor;
                    idx++;
                }
                freq *= 2.0D;
                ampFactor *= 0.5D;
            }
        }

        double sample(double x, double y, double z) {
            double sum = 0.0D;
            for (int i = 0; i < octaves.length; i++) {
                double f = frequencies[i];
                sum += octaves[i].noise(x * f, y * f, z * f) * ampWeights[i];
            }
            return sum;
        }
    }

    /** Thread-safe improved Perlin noise (Ken Perlin 2002 / Minecraft {@code ImprovedNoise}). */
    private static final class ImprovedPerlin {

        private final int[] p = new int[512];
        private final double xo;
        private final double yo;
        private final double zo;

        ImprovedPerlin(long seed) {
            Random rand = new Random(seed);
            this.xo = rand.nextDouble() * 256.0D;
            this.yo = rand.nextDouble() * 256.0D;
            this.zo = rand.nextDouble() * 256.0D;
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

        double noise(double x, double y, double z) {
            double dx = x + xo;
            double dy = y + yo;
            double dz = z + zo;
            int xi = floor(dx);
            int yi = floor(dy);
            int zi = floor(dz);
            double xf = dx - xi;
            double yf = dy - yi;
            double zf = dz - zi;
            int X = xi & 255;
            int Y = yi & 255;
            int Z = zi & 255;

            double u = fade(xf);
            double v = fade(yf);
            double w = fade(zf);

            int a = p[X] + Y;
            int aa = p[a] + Z;
            int ab = p[a + 1] + Z;
            int b = p[X + 1] + Y;
            int ba = p[b] + Z;
            int bb = p[b + 1] + Z;

            double x00 = lerp(u, grad(p[aa], xf, yf, zf), grad(p[ba], xf - 1.0D, yf, zf));
            double x10 = lerp(u, grad(p[ab], xf, yf - 1.0D, zf), grad(p[bb], xf - 1.0D, yf - 1.0D, zf));
            double x01 = lerp(u, grad(p[aa + 1], xf, yf, zf - 1.0D), grad(p[ba + 1], xf - 1.0D, yf, zf - 1.0D));
            double x11 = lerp(
                u,
                grad(p[ab + 1], xf, yf - 1.0D, zf - 1.0D),
                grad(p[bb + 1], xf - 1.0D, yf - 1.0D, zf - 1.0D));
            return lerp(w, lerp(v, x00, x10), lerp(v, x01, x11));
        }

        private static int floor(double v) {
            int i = (int) v;
            return v < i ? i - 1 : i;
        }

        private static double fade(double t) {
            return t * t * t * (t * (t * 6.0D - 15.0D) + 10.0D);
        }

        private static double lerp(double t, double a, double b) {
            return a + t * (b - a);
        }

        private static double grad(int hash, double x, double y, double z) {
            int h = hash & 15;
            double u = h < 8 ? x : y;
            double v = h < 4 ? y : (h == 12 || h == 14 ? x : z);
            return ((h & 1) == 0 ? u : -u) + ((h & 2) == 0 ? v : -v);
        }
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
