package com.marrybye.worldclimatecontroller.api;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import net.minecraft.world.biome.BiomeGenBase;

/** Deterministic biome selector driven by climate, role, ownership priority and weights. */
public final class BiomeSelectionEngine {

    private static final Comparator<BiomeDescriptor> STABLE_ORDER = new Comparator<BiomeDescriptor>() {

        @Override
        public int compare(BiomeDescriptor left, BiomeDescriptor right) {
            return left.stableKey()
                .compareTo(right.stableKey());
        }
    };

    private BiomeSelectionEngine() {}

    public static BiomeGenBase selectBiome(PlacementContext context) {
        BiomeDescriptor descriptor = select(context);
        return descriptor == null ? null : descriptor.getBiome();
    }

    public static BiomeDescriptor select(PlacementContext context) {
        if (context == null) {
            return null;
        }
        List<BiomeDescriptor> all = BiomeRegistry.descriptors();
        if (all.isEmpty()) {
            return null;
        }

        // Exact match first, then progressively relax humidity, height and band distance.
        List<BiomeDescriptor> candidates = filter(all, context, true, true, context.getTemperatureBand());
        if (candidates.isEmpty()) {
            candidates = filter(all, context, false, true, context.getTemperatureBand());
        }
        if (candidates.isEmpty()) {
            candidates = filter(all, context, false, false, context.getTemperatureBand());
        }
        for (int distance = 1; distance <= ClimateBands.BAND_COUNT && candidates.isEmpty(); distance++) {
            for (int sign = -1; sign <= 1 && candidates.isEmpty(); sign += 2) {
                int band = context.getTemperatureBand() + sign * distance;
                if (band < ClimateBands.BAND_FROZEN || band > ClimateBands.BAND_HOT) {
                    continue;
                }
                candidates = filter(all, context, false, false, band);
            }
        }
        if (candidates.isEmpty()) {
            for (BiomeDescriptor descriptor : all) {
                if (descriptor.availableFor(context.getWorldTypeId()) && descriptor.getBiome() != null
                    && descriptor.getRoles()
                        .contains(context.getRole())) {
                    candidates.add(descriptor);
                }
            }
        }
        if (candidates.isEmpty()) {
            return null;
        }

        // Positive priority is an exclusive ownership tier (used by Aqua/RWG/vanilla water biomes).
        int highestPriority = Integer.MIN_VALUE;
        for (BiomeDescriptor descriptor : candidates) {
            highestPriority = Math.max(highestPriority, descriptor.getPriority());
        }
        if (highestPriority > 0) {
            List<BiomeDescriptor> owned = new ArrayList<BiomeDescriptor>();
            for (BiomeDescriptor descriptor : candidates) {
                if (descriptor.getPriority() == highestPriority && descriptor.getWeight() > 0.0F) {
                    owned.add(descriptor);
                }
            }
            if (!owned.isEmpty()) {
                candidates = owned;
            }
        }

        List<BiomeDescriptor> weighted = new ArrayList<BiomeDescriptor>();
        float totalWeight = 0.0F;
        for (BiomeDescriptor descriptor : candidates) {
            if (descriptor.getWeight() > 0.0F) {
                weighted.add(descriptor);
                totalWeight += descriptor.getWeight();
            }
        }
        if (weighted.isEmpty()) {
            return candidates.get(0);
        }
        Collections.sort(weighted, STABLE_ORDER);
        double unit = context.isRegionAnchored()
            ? unitHash(
                context.getSeed(),
                context.getRegionX(),
                context.getRegionZ(),
                context.getRole()
                    .ordinal(),
                context.getTemperatureBand())
            : context.getPlacementVariation();
        double roll = unit * totalWeight;
        float cursor = 0.0F;
        for (BiomeDescriptor descriptor : weighted) {
            cursor += descriptor.getWeight();
            if (roll < cursor) {
                return descriptor;
            }
        }
        return weighted.get(weighted.size() - 1);
    }

    private static List<BiomeDescriptor> filter(List<BiomeDescriptor> all, PlacementContext context,
        boolean strictHumidity, boolean strictHeight, int band) {
        List<BiomeDescriptor> result = new ArrayList<BiomeDescriptor>();
        for (BiomeDescriptor descriptor : all) {
            if (descriptor.getBiome() == null || !descriptor.availableFor(context.getWorldTypeId())) {
                continue;
            }
            if (!descriptor.getRoles()
                .contains(context.getRole())) {
                continue;
            }
            if (band < descriptor.getMinTemperatureBand() || band > descriptor.getMaxTemperatureBand()) {
                continue;
            }
            if (context.getTemperature() < descriptor.getMinTemperature()
                || context.getTemperature() > descriptor.getMaxTemperature()) {
                continue;
            }
            if (strictHumidity && (context.getHumidity() < descriptor.getMinHumidity()
                || context.getHumidity() > descriptor.getMaxHumidity())) {
                continue;
            }
            if (strictHeight && context.hasKnownTerrainHeight()) {
                int height = context.getTerrainHeight();
                if (height < descriptor.getMinTerrainHeight() || height > descriptor.getMaxTerrainHeight()) {
                    continue;
                }
            }
            result.add(descriptor);
        }
        return result;
    }

    private static double unitHash(long seed, int regionX, int regionZ, int role, int band) {
        long h = seed ^ 0x9E3779B97F4A7C15L;
        h = mix(h ^ regionX * 0xBF58476D1CE4E5B9L);
        h = mix(h ^ regionZ * 0x94D049BB133111EBL);
        h = mix(h ^ ((long) role * 0xD6E8FEB86659FD93L));
        h = mix(h ^ ((long) band * 0xA0761D6478BD642FL));
        return ((h >>> 11) & 0x1FFFFFFFFFFFFFL) / (double) (1L << 53);
    }

    private static long mix(long value) {
        long z = value + 0x9E3779B97F4A7C15L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }
}
