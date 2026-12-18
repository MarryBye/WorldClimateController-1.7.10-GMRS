package com.marrybye.worldclimatecontroller.api;

import net.minecraft.world.biome.BiomeGenBase;

import com.marrybye.worldclimatecontroller.Config;

/**
 * Deterministic biome selector driven by climate, role, ownership priority, weights and coherent per-descriptor
 * placement fields.
 *
 * <p>
 * Constraints are soft at climate and height borders: descriptors inside their range have full comfort, descriptors
 * just outside fade smoothly over a narrow tolerance band while they compete through their own coherent fields. This
 * removes hard 1-block threshold flips (for example savanna/jungle at the humidity threshold) and gives every
 * descriptor organic regions instead of nested bands cut out of one shared scalar noise. Raw descriptor temperature
 * ranges remain hard sub-band edges so cold-snowy borders stay aligned with WCC snow decisions. Positive priority is
 * still an exclusive owner tier (used by Aqua/RWG/vanilla water biomes). Anchored contexts keep deterministic
 * per-cell selection for island cells/sites. Higher weight makes a descriptor more likely to win its region, and
 * {@link BiomeDescriptor#placementScale(float)} scales that descriptor's region size. Ties resolve by stable key.
 */
public final class BiomeSelectionEngine {

    private static final float TEMPERATURE_EDGE_SOFTNESS = 0.08F;
    private static final float HUMIDITY_EDGE_SOFTNESS = 0.10F;
    private static final float HEIGHT_EDGE_SOFTNESS = 8.0F;
    private static final float HARD_TEMPERATURE_PENALTY = 1000.0F;
    private static final float WEIGHT_BIAS = 0.25F;
    private static final float MIN_COMFORT = 0.01F;
    private static final float FALLBACK_EPSILON = 1.0E-4F;

    private static final ThreadLocal<Scratch> SCRATCH = new ThreadLocal<Scratch>() {

        @Override
        protected Scratch initialValue() {
            return new Scratch();
        }
    };

    private static final class Scratch {

        BiomeDescriptor[] descriptors = new BiomeDescriptor[16];
        float[] penalties = new float[16];
        int[] eligible = new int[16];

        void ensure(int size) {
            if (descriptors.length < size) {
                int capacity = Math.max(size, descriptors.length * 2);
                descriptors = new BiomeDescriptor[capacity];
                penalties = new float[capacity];
                eligible = new int[capacity];
            }
        }
    }

    private BiomeSelectionEngine() {}

    public static BiomeGenBase selectBiome(PlacementContext context) {
        BiomeDescriptor descriptor = select(context);
        return descriptor == null ? null : descriptor.getBiome();
    }

    public static BiomeDescriptor select(PlacementContext context) {
        if (context == null) {
            return null;
        }
        java.util.List<BiomeDescriptor> all = BiomeRegistry.descriptors();
        if (all.isEmpty()) {
            return null;
        }

        Scratch scratch = SCRATCH.get();
        scratch.ensure(all.size());
        BiomeDescriptor[] candidates = scratch.descriptors;
        float[] penalties = scratch.penalties;

        String fallbackKey = null;
        BiomeDescriptor fallback = null;
        int count = 0;
        float minPenalty = Float.MAX_VALUE;

        for (int i = 0; i < all.size(); i++) {
            BiomeDescriptor descriptor = all.get(i);
            if (descriptor == null || descriptor.getBiome() == null
                || !descriptor.getRoles()
                    .contains(context.getRole())
                || !descriptor.availableFor(context.getWorldTypeId())) {
                continue;
            }
            String key = descriptor.stableKey();
            if (fallback == null || key.compareTo(fallbackKey) < 0) {
                fallback = descriptor;
                fallbackKey = key;
            }
            if (descriptor.getWeight() <= 0.0F) {
                continue;
            }
            float penalty = candidatePenalty(descriptor, context);
            candidates[count] = descriptor;
            penalties[count] = penalty;
            if (penalty < minPenalty) {
                minPenalty = penalty;
            }
            count++;
        }

        if (count == 0) {
            return fallback;
        }

        boolean anyNear = minPenalty <= 1.0F;
        float threshold = anyNear ? 1.0F : minPenalty + FALLBACK_EPSILON;
        int[] eligible = scratch.eligible;
        int eligibleCount = 0;
        int maxPositivePriority = 0;
        for (int i = 0; i < count; i++) {
            if (penalties[i] > threshold + FALLBACK_EPSILON) {
                continue;
            }
            BiomeDescriptor descriptor = candidates[i];
            eligible[eligibleCount++] = i;
            if (descriptor.getPriority() > maxPositivePriority) {
                maxPositivePriority = descriptor.getPriority();
            }
        }
        if (eligibleCount == 0) {
            return fallback;
        }
        if (maxPositivePriority > 0) {
            int kept = 0;
            for (int i = 0; i < eligibleCount; i++) {
                int index = eligible[i];
                if (candidates[index].getPriority() == maxPositivePriority) {
                    eligible[kept++] = index;
                }
            }
            eligibleCount = kept;
        }

        float maxWeight = 0.0F;
        for (int i = 0; i < eligibleCount; i++) {
            float weight = candidates[eligible[i]].getWeight();
            if (weight > maxWeight) {
                maxWeight = weight;
            }
        }
        if (maxWeight <= 0.0F) {
            return fallback;
        }

        BiomeDescriptor best = null;
        String bestKey = null;
        float bestScore = -Float.MAX_VALUE;
        for (int i = 0; i < eligibleCount; i++) {
            int index = eligible[i];
            BiomeDescriptor descriptor = candidates[index];
            float penalty = penalties[index];
            float field;
            if (context.isRegionAnchored()) {
                field = (float) unitHash(
                    context.getSeed(),
                    context.getRegionX(),
                    context.getRegionZ(),
                    context.getRole()
                        .ordinal(),
                    descriptor.placementSalt());
            } else {
                float regionSize = Math.max(32.0F, Config.biomeRegionSize * descriptor.getPlacementScale());
                field = PlacementField.sample(
                    context.getSeed(),
                    descriptor.placementSalt(),
                    context.getBlockX() / (double) regionSize,
                    context.getBlockZ() / (double) regionSize);
            }
            float weightNorm = descriptor.getWeight() / maxWeight;
            float bias = WEIGHT_BIAS * (weightNorm - 1.0F);
            float score = (field + bias) * comfort(penalty);
            if (best == null || score > bestScore) {
                best = descriptor;
                bestScore = score;
                bestKey = descriptor.stableKey();
            } else if (score == bestScore) {
                String key = descriptor.stableKey();
                if (key.compareTo(bestKey) < 0) {
                    best = descriptor;
                    bestKey = key;
                }
            }
        }
        return best;
    }

    private static float candidatePenalty(BiomeDescriptor descriptor, PlacementContext context) {
        float penalty = 0.0F;
        float temperature = context.getTemperature();
        if (temperature < descriptor.getMinTemperature() || temperature > descriptor.getMaxTemperature()) {
            penalty += HARD_TEMPERATURE_PENALTY;
        }
        int band = context.getTemperatureBand();
        if (band < descriptor.getMinTemperatureBand()) {
            float bandMin = bandLower(descriptor.getMinTemperatureBand());
            if (temperature < bandMin) {
                penalty += (bandMin - temperature) / TEMPERATURE_EDGE_SOFTNESS;
            }
        } else if (band > descriptor.getMaxTemperatureBand()) {
            float bandMax = bandUpper(descriptor.getMaxTemperatureBand());
            if (temperature > bandMax) {
                penalty += (temperature - bandMax) / TEMPERATURE_EDGE_SOFTNESS;
            }
        }
        float humidity = context.getHumidity();
        if (humidity < descriptor.getMinHumidity()) {
            penalty += (descriptor.getMinHumidity() - humidity) / HUMIDITY_EDGE_SOFTNESS;
        } else if (humidity > descriptor.getMaxHumidity()) {
            penalty += (humidity - descriptor.getMaxHumidity()) / HUMIDITY_EDGE_SOFTNESS;
        }
        if (context.hasKnownTerrainHeight()) {
            int height = context.getTerrainHeight();
            if (height < descriptor.getMinTerrainHeight()) {
                penalty += (descriptor.getMinTerrainHeight() - height) / HEIGHT_EDGE_SOFTNESS;
            } else if (height > descriptor.getMaxTerrainHeight()) {
                penalty += (height - descriptor.getMaxTerrainHeight()) / HEIGHT_EDGE_SOFTNESS;
            }
        }
        return penalty;
    }

    private static float comfort(float penalty) {
        if (penalty <= 1.0F) {
            float k = 1.0F - penalty;
            float value = k * k;
            return value < MIN_COMFORT ? MIN_COMFORT : value;
        }
        float value = 1.0F / (1.0F + penalty);
        return value < MIN_COMFORT ? MIN_COMFORT : value;
    }

    private static float bandLower(int band) {
        switch (band) {
            case ClimateBands.BAND_FROZEN:
                return -1.0F;
            case ClimateBands.BAND_COLD:
                return ClimateBands.TEMP_FROZEN_MAX;
            case ClimateBands.BAND_TEMPERATE:
                return ClimateBands.TEMP_COLD_MAX;
            case ClimateBands.BAND_WARM:
                return ClimateBands.TEMP_TEMPERATE_MAX;
            default:
                return ClimateBands.TEMP_WARM_MAX;
        }
    }

    private static float bandUpper(int band) {
        switch (band) {
            case ClimateBands.BAND_FROZEN:
                return ClimateBands.TEMP_FROZEN_MAX;
            case ClimateBands.BAND_COLD:
                return ClimateBands.TEMP_COLD_MAX;
            case ClimateBands.BAND_TEMPERATE:
                return ClimateBands.TEMP_TEMPERATE_MAX;
            case ClimateBands.BAND_WARM:
                return ClimateBands.TEMP_WARM_MAX;
            default:
                return 1.0F;
        }
    }

    private static double unitHash(long seed, int regionX, int regionZ, int role, long descriptorSalt) {
        long h = seed ^ 0x9E3779B97F4A7C15L;
        h = mix(h ^ regionX * 0xBF58476D1CE4E5B9L);
        h = mix(h ^ regionZ * 0x94D049BB133111EBL);
        h = mix(h ^ ((long) role * 0xD6E8FEB86659FD93L));
        h = mix(h ^ descriptorSalt);
        return ((h >>> 11) & 0x1FFFFFFFFFFFFFL) / (double) (1L << 53);
    }

    private static long mix(long value) {
        long z = value + 0x9E3779B97F4A7C15L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }
}
