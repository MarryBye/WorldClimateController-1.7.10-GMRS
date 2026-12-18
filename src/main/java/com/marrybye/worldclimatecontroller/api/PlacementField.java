package com.marrybye.worldclimatecontroller.api;

/**
 * Small deterministic 2D gradient-noise field used by the placement engine for independent per-descriptor biome
 * regions. The lattice is salted by the descriptor's stable key and the world seed, so every descriptor owns a
 * coherent field without registration-order dependence.
 */
final class PlacementField {

    private static final double SECOND_OCTAVE_X = 13.7D;
    private static final double SECOND_OCTAVE_Z = -9.3D;
    private static final double SECOND_OCTAVE_FREQUENCY = 2.07D;
    private static final double DIAGONAL = 0.7071067811865476D;
    private static final long OCTAVE_SALT = 0x9E3779B97F4A7C15L;

    private PlacementField() {}

    /** Coherent placement field in [0, 1] for a seed/salt pair at world-scaled coordinates. */
    static float sample(long seed, long salt, double x, double z) {
        long primarySalt = seed ^ salt;
        double primary = gradient(primarySalt, x, z);
        double secondary = gradient(
            primarySalt ^ OCTAVE_SALT,
            x * SECOND_OCTAVE_FREQUENCY + SECOND_OCTAVE_X,
            z * SECOND_OCTAVE_FREQUENCY + SECOND_OCTAVE_Z);
        float value = (float) (0.5D + (primary * 0.72D + secondary * 0.28D) * 0.82D);
        return value < 0.0F ? 0.0F : (value > 1.0F ? 1.0F : value);
    }

    private static double gradient(long salt, double x, double z) {
        long xi = (long) Math.floor(x);
        long zi = (long) Math.floor(z);
        double xf = x - xi;
        double zf = z - zi;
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

    private static long mix(long value) {
        long z = value + 0x9E3779B97F4A7C15L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    private static double fade(double t) {
        return t * t * t * (t * (t * 6.0D - 15.0D) + 10.0D);
    }
}
