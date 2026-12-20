package com.marrybye.worldclimatecontroller.core;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Deterministic, thread-safe climate map for one (seed, dimension, algorithm version, climate variation) key.
 *
 * <p>
 * This is layer 1 (core): the file has no {@code net.minecraft.*} or {@code cpw.mods.*} imports. The map is evaluated
 * on a coarse 16-block grid with bilinear interpolation and a bounded per-instance LRU tile cache. All arithmetic in
 * the map-determining chain uses double precision, integer hashing and {@link StrictMath#sqrt}/{@link StrictMath#floor}
 * only; there is no {@link Math#sin}, {@link Math#cos}, {@link Math#pow}, {@link Math#tanh} or float in the chain, so
 * results are reproducible across JVMs. There is no static mutable state: every cache belongs to this instance and is
 * released by {@link #close()}.
 */
public final class ClimateMap implements AutoCloseable {

    public static final double GRID_STEP = 16.0D;
    /** Number of grid cells per cache tile along each axis. */
    public static final int TILE_CELLS = 16;
    private static final int TILE_NODES = TILE_CELLS + 1;
    /** Maximum number of cached tiles per map instance (~64 * 17 * 17 * 2 doubles, about 300 KiB). */
    public static final int MAX_CACHE_TILES = 64;

    private static final double BASE_CLIMATE_PERIOD = 6400.0D;

    private static final double TEMP_WARP_LARGE_AMPLITUDE = 0.52D;
    private static final double TEMP_WARP_LARGE_FREQUENCY = 0.62D;
    private static final double TEMP_WARP_FINE_AMPLITUDE = 0.10D;
    private static final double TEMP_WARP_FINE_FREQUENCY = 1.55D;
    private static final double WAVE_CORNER_SOFTNESS = 0.035D;

    private static final double HUMIDITY_LARGE_U_FREQUENCY = 1.32D;
    private static final double HUMIDITY_LARGE_V_FREQUENCY = 0.82D;
    private static final double HUMIDITY_FINE_U_FREQUENCY = 2.55D;
    private static final double HUMIDITY_FINE_V_FREQUENCY = 1.68D;
    private static final double HUMIDITY_FINE_AMPLITUDE = 0.28D;
    private static final double HUMIDITY_WARP_FREQUENCY = 0.55D;
    private static final double HUMIDITY_WARP_U_AMPLITUDE = 0.22D;
    private static final double HUMIDITY_WARP_V_AMPLITUDE = 0.12D;
    private static final double HUMIDITY_SCALE = 1.55D;

    private static final int ALTITUDE_COOLING_START = 80;
    private static final double ALTITUDE_LAPSE_PER_BLOCK = 0.05D / 40.0D;

    private final long seed;
    private final int dimensionId;
    private final ClimateParams params;
    private final double frequencyScale;

    private final double temperatureAxisX;
    private final double temperatureAxisZ;
    private final double humidityAxisX;
    private final double humidityAxisZ;

    private final GradientNoise2D temperatureWarpLarge;
    private final GradientNoise2D temperatureWarpFine;
    private final GradientNoise2D humidityWarp;
    private final GradientNoise2D humidityLarge;
    private final GradientNoise2D humidityFine;

    private final double temperatureOffsetX;
    private final double temperatureOffsetZ;
    private final double temperatureFineOffsetX;
    private final double temperatureFineOffsetZ;
    private final double humidityWarpOffsetX;
    private final double humidityWarpOffsetZ;
    private final double humidityWarpOffset2X;
    private final double humidityWarpOffset2Z;
    private final double humidityOffsetX;
    private final double humidityOffsetZ;
    private final double humidityFineOffsetX;
    private final double humidityFineOffsetZ;

    private final Object cacheLock = new Object();
    private final Map<Long, Tile> cache = new LinkedHashMap<Long, Tile>(32, 0.75F, true) {

        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, Tile> eldest) {
            return size() > MAX_CACHE_TILES;
        }
    };

    public ClimateMap(long seed, int dimensionId, ClimateParams params) {
        this.seed = seed;
        this.dimensionId = dimensionId;
        this.params = params == null ? ClimateParams.defaults() : params;
        int variation = ClimateParams.clampVariation(this.params.getClimateVariation());
        this.frequencyScale = 1.0D + (variation / 100.0D);

        long axisHash = splitMix(seedFor(0x243F6A8885A308D3L));
        double ax = (((axisHash & 0xFFFFL) / 32767.5D) - 1.0D);
        double az = ((((axisHash >>> 16) & 0xFFFFL) / 32767.5D) - 1.0D);
        double axisLength = StrictMath.sqrt(ax * ax + az * az);
        if (axisLength < 1.0E-6D) {
            ax = 1.0D;
            az = 0.0D;
            axisLength = 1.0D;
        }
        this.temperatureAxisX = ax / axisLength;
        this.temperatureAxisZ = az / axisLength;

        long humidityAxisHash = splitMix(seedFor(0x13198A2E03707344L));
        double hx = (((humidityAxisHash & 0xFFFFL) / 32767.5D) - 1.0D);
        double hz = ((((humidityAxisHash >>> 16) & 0xFFFFL) / 32767.5D) - 1.0D);
        double hLength = StrictMath.sqrt(hx * hx + hz * hz);
        if (hLength < 1.0E-6D) {
            hx = 0.0D;
            hz = 1.0D;
            hLength = 1.0D;
        }
        this.humidityAxisX = hx / hLength;
        this.humidityAxisZ = hz / hLength;

        this.temperatureWarpLarge = new GradientNoise2D(seedFor(0xA4093822299F31D0L));
        this.temperatureWarpFine = new GradientNoise2D(seedFor(0x082EFA98EC4E6C89L));
        this.humidityWarp = new GradientNoise2D(seedFor(0x452821E638D01377L));
        this.humidityLarge = new GradientNoise2D(seedFor(0xBE5466CF34E90C6CL));
        this.humidityFine = new GradientNoise2D(seedFor(0xC0AC29B7C97C50DDL));

        this.temperatureOffsetX = offset(seedFor(0x9216D5D98979FB1BL));
        this.temperatureOffsetZ = offset(seedFor(0xD1310BA698DFB5ACL));
        this.temperatureFineOffsetX = offset(seedFor(0x2FFD72DBD01ADFB7L));
        this.temperatureFineOffsetZ = offset(seedFor(0xB8E1AFED6A267E96L));
        this.humidityWarpOffsetX = offset(seedFor(0xBA7C9045F12C7F99L));
        this.humidityWarpOffsetZ = offset(seedFor(0x24A19947B3916CF7L));
        this.humidityWarpOffset2X = offset(seedFor(0x0801F2E2858EFC16L));
        this.humidityWarpOffset2Z = offset(seedFor(0x636920D871574E69L));
        this.humidityOffsetX = offset(seedFor(0xA458FEA3F4933D7EL));
        this.humidityOffsetZ = offset(seedFor(0x0D95748F728EB658L));
        this.humidityFineOffsetX = offset(seedFor(0x18BCD5882154AEE7L));
        this.humidityFineOffsetZ = offset(seedFor(0x7B54A41DC25A59B5L));
    }

    public long getSeed() {
        return seed;
    }

    public int getDimensionId() {
        return dimensionId;
    }

    public ClimateParams getParams() {
        return params;
    }

    public int getAlgorithmVersion() {
        return params.getAlgorithmVersion();
    }

    /** Raw banded climate temperature parameter in [-1, 1] at block coordinates. */
    public double getTemperature(int blockX, int blockZ) {
        int gridX = Math.floorDiv(blockX, (int) GRID_STEP);
        int gridZ = Math.floorDiv(blockZ, (int) GRID_STEP);
        Tile tile = tileForGrid(gridX, gridZ);
        int localX = gridX - Math.floorDiv(gridX, TILE_CELLS) * TILE_CELLS;
        int localZ = gridZ - Math.floorDiv(gridZ, TILE_CELLS) * TILE_CELLS;
        double fx = (blockX - gridX * GRID_STEP) / GRID_STEP;
        double fz = (blockZ - gridZ * GRID_STEP) / GRID_STEP;
        return interpolate(tile.temperature, localX, localZ, fx, fz);
    }

    /** Broad humidity parameter in [-1, 1] at block coordinates. */
    public double getHumidity(int blockX, int blockZ) {
        int gridX = Math.floorDiv(blockX, (int) GRID_STEP);
        int gridZ = Math.floorDiv(blockZ, (int) GRID_STEP);
        Tile tile = tileForGrid(gridX, gridZ);
        int localX = gridX - Math.floorDiv(gridX, TILE_CELLS) * TILE_CELLS;
        int localZ = gridZ - Math.floorDiv(gridZ, TILE_CELLS) * TILE_CELLS;
        double fx = (blockX - gridX * GRID_STEP) / GRID_STEP;
        double fz = (blockZ - gridZ * GRID_STEP) / GRID_STEP;
        return interpolate(tile.humidity, localX, localZ, fx, fz);
    }

    /** Evaluates both fields from one cache/tile lookup. {@code out} must have length at least 2. */
    public void sampleClimate(int blockX, int blockZ, double[] out) {
        int gridX = Math.floorDiv(blockX, (int) GRID_STEP);
        int gridZ = Math.floorDiv(blockZ, (int) GRID_STEP);
        Tile tile = tileForGrid(gridX, gridZ);
        int localX = gridX - Math.floorDiv(gridX, TILE_CELLS) * TILE_CELLS;
        int localZ = gridZ - Math.floorDiv(gridZ, TILE_CELLS) * TILE_CELLS;
        double fx = (blockX - gridX * GRID_STEP) / GRID_STEP;
        double fz = (blockZ - gridZ * GRID_STEP) / GRID_STEP;
        out[0] = interpolate(tile.temperature, localX, localZ, fx, fz);
        out[1] = interpolate(tile.humidity, localX, localZ, fx, fz);
    }

    public ClimateSample sample(int blockX, int blockZ) {
        double[] out = new double[2];
        sampleClimate(blockX, blockZ, out);
        return new ClimateSample(blockX, blockZ, out[0], out[1]);
    }

    /**
     * Raw climate temperature adjusted for altitude. Above y=80 temperature falls smoothly so high peaks and mountain
     * ranges become cold even in otherwise temperate belts. The returned value is clamped to [-1, 1].
     */
    public double getTemperatureAtHeight(int blockX, int blockY, int blockZ) {
        double temperature = getTemperature(blockX, blockZ);
        if (blockY > ALTITUDE_COOLING_START) {
            temperature -= (blockY - ALTITUDE_COOLING_START) * ALTITUDE_LAPSE_PER_BLOCK;
        }
        return temperature < -1.0D ? -1.0D : (temperature > 1.0D ? 1.0D : temperature);
    }

    /** Number of tiles currently held by this map instance's bounded cache. */
    public int getCacheSize() {
        synchronized (cacheLock) {
            return cache.size();
        }
    }

    /** Clears the per-instance tile cache; subsequent queries recompute identical values. */
    public void clearCache() {
        synchronized (cacheLock) {
            cache.clear();
        }
    }

    @Override
    public void close() {
        clearCache();
    }

    private Tile tileForGrid(int gridX, int gridZ) {
        int tileX = Math.floorDiv(gridX, TILE_CELLS);
        int tileZ = Math.floorDiv(gridZ, TILE_CELLS);
        long key = (((long) tileX) << 32) | (tileZ & 0xFFFFFFFFL);
        synchronized (cacheLock) {
            Tile cached = cache.get(key);
            if (cached != null) {
                return cached;
            }
        }
        Tile created = computeTile(tileX, tileZ);
        synchronized (cacheLock) {
            Tile raced = cache.get(key);
            if (raced != null) {
                return raced;
            }
            cache.put(key, created);
            return created;
        }
    }

    private Tile computeTile(int tileX, int tileZ) {
        Tile tile = new Tile();
        int baseNodeX = tileX * TILE_CELLS;
        int baseNodeZ = tileZ * TILE_CELLS;
        for (int localZ = 0; localZ < TILE_NODES; localZ++) {
            for (int localX = 0; localX < TILE_NODES; localX++) {
                double blockX = (double) (baseNodeX + localX) * GRID_STEP;
                double blockZ = (double) (baseNodeZ + localZ) * GRID_STEP;
                int index = localX + localZ * TILE_NODES;
                tile.temperature[index] = computeTemperature(blockX, blockZ);
                tile.humidity[index] = computeHumidity(blockX, blockZ);
            }
        }
        return tile;
    }

    private static double interpolate(double[] nodes, int localX, int localZ, double fx, double fz) {
        int base = localX + localZ * TILE_NODES;
        double n00 = nodes[base];
        double n10 = nodes[base + 1];
        double n01 = nodes[base + TILE_NODES];
        double n11 = nodes[base + TILE_NODES + 1];
        double nx0 = n00 + (n10 - n00) * fx;
        double nx1 = n01 + (n11 - n01) * fx;
        return nx0 + (nx1 - nx0) * fz;
    }

    private double computeTemperature(double blockX, double blockZ) {
        double invPeriod = frequencyScale / BASE_CLIMATE_PERIOD;
        double rx = blockX * invPeriod;
        double rz = blockZ * invPeriod;
        double u = rx * temperatureAxisX + rz * temperatureAxisZ;
        double v = -rx * temperatureAxisZ + rz * temperatureAxisX;

        double largeWarp = temperatureWarpLarge.sample(
            u * TEMP_WARP_LARGE_FREQUENCY + temperatureOffsetX,
            v * TEMP_WARP_LARGE_FREQUENCY + temperatureOffsetZ);
        double fineWarp = temperatureWarpFine.sample(
            u * TEMP_WARP_FINE_FREQUENCY + temperatureFineOffsetX,
            v * TEMP_WARP_FINE_FREQUENCY + temperatureFineOffsetZ);
        double phase = u + TEMP_WARP_LARGE_AMPLITUDE * largeWarp + TEMP_WARP_FINE_AMPLITUDE * fineWarp;

        double cycle = phase - StrictMath.floor(phase);
        double distanceFromTrough = StrictMath.abs(cycle - 0.5D);
        double smoothDistance = StrictMath
            .sqrt(distanceFromTrough * distanceFromTrough + WAVE_CORNER_SOFTNESS * WAVE_CORNER_SOFTNESS);
        double peakDistance = StrictMath.sqrt(0.25D + WAVE_CORNER_SOFTNESS * WAVE_CORNER_SOFTNESS);
        double triangle = 2.0D * (smoothDistance - WAVE_CORNER_SOFTNESS) / (peakDistance - WAVE_CORNER_SOFTNESS) - 1.0D;
        // Shape the triangular wave so middle bands are wider and frozen/hot cores are not oversized (power 1.25):
        // |t|^1.25 = |t| * sqrt(sqrt(|t|)), computed without Math.pow for cross-JVM reproducibility.
        double absTriangle = triangle < 0.0D ? -triangle : triangle;
        double shapedMagnitude = absTriangle * StrictMath.sqrt(StrictMath.sqrt(absTriangle));
        double shaped = triangle < 0.0D ? -shapedMagnitude : shapedMagnitude;
        return clampUnit(shaped);
    }

    private double computeHumidity(double blockX, double blockZ) {
        double invPeriod = frequencyScale / BASE_CLIMATE_PERIOD;
        double rx = blockX * invPeriod;
        double rz = blockZ * invPeriod;
        double u = rx * humidityAxisX + rz * humidityAxisZ;
        double v = -rx * humidityAxisZ + rz * humidityAxisX;

        double warpU = humidityWarp.sample(
            u * HUMIDITY_WARP_FREQUENCY + humidityWarpOffsetX,
            v * HUMIDITY_WARP_FREQUENCY + humidityWarpOffsetZ);
        double warpV = humidityWarp.sample(
            u * HUMIDITY_WARP_FREQUENCY + humidityWarpOffset2X,
            v * HUMIDITY_WARP_FREQUENCY + humidityWarpOffset2Z);
        double wu = u + HUMIDITY_WARP_U_AMPLITUDE * warpU;
        double wv = v + HUMIDITY_WARP_V_AMPLITUDE * warpV;

        double large = humidityLarge.sample(
            wu * HUMIDITY_LARGE_U_FREQUENCY + humidityOffsetX,
            wv * HUMIDITY_LARGE_V_FREQUENCY + humidityOffsetZ);
        double fine = humidityFine.sample(
            wu * HUMIDITY_FINE_U_FREQUENCY + humidityFineOffsetX,
            wv * HUMIDITY_FINE_V_FREQUENCY + humidityFineOffsetZ);
        double raw = (large + HUMIDITY_FINE_AMPLITUDE * fine) * HUMIDITY_SCALE;
        // Rational tanh approximation, pure double arithmetic and strictly monotonic.
        double raw2 = raw * raw;
        double shaped = raw * (27.0D + raw2) / (27.0D + 9.0D * raw2);
        return clampUnit(shaped);
    }

    private long seedFor(long salt) {
        return splitMix(seed ^ salt ^ ((long) dimensionId * 0x9E3779B97F4A7C15L));
    }

    private static double clampUnit(double value) {
        return value < -1.0D ? -1.0D : (value > 1.0D ? 1.0D : value);
    }

    private static double offset(long bits) {
        return ((bits >>> 11) * (1.0D / (double) (1L << 53)) - 0.5D) * 4096.0D;
    }

    private static long splitMix(long value) {
        long z = value + 0x9E3779B97F4A7C15L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    private static final class Tile {

        final double[] temperature = new double[TILE_NODES * TILE_NODES];
        final double[] humidity = new double[TILE_NODES * TILE_NODES];
    }

    /**
     * Thread-safe seeded 2D gradient noise using eight fixed integer-unit gradient directions and quintic
     * interpolation. No trigonometric functions are evaluated.
     */
    private static final class GradientNoise2D {

        private static final double D = 0.7071067811865476D;
        private static final double[] GRAD_X = { 1.0D, D, 0.0D, -D, -1.0D, -D, 0.0D, D };
        private static final double[] GRAD_Z = { 0.0D, D, 1.0D, D, 0.0D, -D, -1.0D, -D };

        private final int[] perm = new int[512];

        GradientNoise2D(long noiseSeed) {
            int[] table = new int[256];
            for (int i = 0; i < 256; i++) {
                table[i] = i;
            }
            long state = noiseSeed;
            for (int i = 255; i > 0; i--) {
                state = splitMix(state);
                int j = (int) ((state >>> 1) % (i + 1));
                int swap = table[i];
                table[i] = table[j];
                table[j] = swap;
            }
            for (int i = 0; i < 512; i++) {
                perm[i] = table[i & 255];
            }
        }

        double sample(double x, double z) {
            double xFloor = StrictMath.floor(x);
            double zFloor = StrictMath.floor(z);
            int xi = (int) xFloor;
            int zi = (int) zFloor;
            double xf = x - xFloor;
            double zf = z - zFloor;
            double u = PlacementField.fade(xf);
            double v = PlacementField.fade(zf);
            int x0 = xi & 255;
            int z0 = zi & 255;
            int aa = perm[perm[x0] + z0];
            int ab = perm[perm[x0] + z0 + 1];
            int ba = perm[perm[x0 + 1] + z0];
            int bb = perm[perm[x0 + 1] + z0 + 1];
            double n00 = gradient(aa, xf, zf);
            double n10 = gradient(ba, xf - 1.0D, zf);
            double n01 = gradient(ab, xf, zf - 1.0D);
            double n11 = gradient(bb, xf - 1.0D, zf - 1.0D);
            double nx0 = n00 + u * (n10 - n00);
            double nx1 = n01 + u * (n11 - n01);
            double value = nx0 + v * (nx1 - nx0);
            return value < -1.0D ? -1.0D : (value > 1.0D ? 1.0D : value);
        }

        private static double gradient(int hash, double x, double z) {
            int dir = hash & 7;
            return (GRAD_X[dir] * x + GRAD_Z[dir] * z) * 1.4142135623730951D;
        }
    }
}
