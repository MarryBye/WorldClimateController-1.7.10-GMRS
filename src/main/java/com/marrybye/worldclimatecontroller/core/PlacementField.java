package com.marrybye.worldclimatecontroller.core;

/**
 * Deterministic smooth 2D gradient-noise field in double precision used for coherent per-descriptor biome regions.
 *
 * <p>
 * The lattice is salted by the descriptor's stable key and the world seed, so every descriptor owns a coherent field
 * without registration-order dependence. A single low-frequency octave keeps biome regions wide and calm instead of
 * shredding their borders. This class lives in the core layer and uses only deterministic integer hashing and IEEE
 * double arithmetic (no {@link Math#sin}, {@link Math#cos} or float values in the placement chain).
 */
public final class PlacementField {

    private static final double DIAGONAL = 0.7071067811865476D;
    private static final double NORMALIZE = 1.6D;

    private PlacementField() {}

    /** Coherent placement field in [0, 1] for a seed/salt pair at world-scaled coordinates. */
    public static double sample(long seed, long salt, double x, double z) {
        long offsetHash = mix(salt ^ 0xD1B54A32D192ED03L);
        double offsetX = ((offsetHash >>> 11) * (1.0D / (double) (1L << 53)) - 0.5D) * 8192.0D;
        double offsetZ = ((mix(offsetHash ^ 0x94D049BB133111EBL) >>> 11) * (1.0D / (double) (1L << 53)) - 0.5D)
            * 8192.0D;
        double value = 0.5D + gradient(seed ^ salt, x + offsetX, z + offsetZ) * NORMALIZE;
        return value < 0.0D ? 0.0D : (value > 1.0D ? 1.0D : value);
    }

    private static double gradient(long salt, double x, double z) {
        double xiDouble = StrictMath.floor(x);
        double ziDouble = StrictMath.floor(z);
        long xi = (long) xiDouble;
        long zi = (long) ziDouble;
        double xf = x - xiDouble;
        double zf = z - ziDouble;
        double u = fade(xf);
        double v = fade(zf);
        double n00 = dot(hash(salt, xi, zi), xf, zf);
        double n10 = dot(hash(salt, xi + 1L, zi), xf - 1.0D, zf);
        double n01 = dot(hash(salt, xi, zi + 1L), xf, zf - 1.0D);
        double n11 = dot(hash(salt, xi + 1L, zi + 1L), xf - 1.0D, zf - 1.0D);
        double nx0 = n00 + (n10 - n00) * u;
        double nx1 = n01 + (n11 - n01) * u;
        return nx0 + (nx1 - nx0) * v;
    }

    private static double dot(long hash, double x, double z) {
        switch ((int) (hash & 7L)) {
            case 0:
                return x;
            case 1:
                return -x;
            case 2:
                return z;
            case 3:
                return -z;
            case 4:
                return (x + z) * DIAGONAL;
            case 5:
                return (x - z) * DIAGONAL;
            case 6:
                return (-x + z) * DIAGONAL;
            default:
                return (-x - z) * DIAGONAL;
        }
    }

    private static long hash(long salt, long x, long z) {
        long h = salt ^ (x * 0x9E3779B97F4A7C15L);
        h = mix(h);
        h ^= z * 0xC2B2AE3D27D4EB4FL;
        return mix(h);
    }

    public static long mix(long value) {
        long z = value + 0x9E3779B97F4A7C15L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    public static double fade(double t) {
        return t * t * t * (t * (t * 6.0D - 15.0D) + 10.0D);
    }
}
