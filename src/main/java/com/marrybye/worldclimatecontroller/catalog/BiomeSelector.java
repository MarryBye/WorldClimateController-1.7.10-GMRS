package com.marrybye.worldclimatecontroller.catalog;

import java.util.List;

import net.minecraft.world.biome.BiomeGenBase;

import com.marrybye.worldclimatecontroller.core.ClimateBands;
import com.marrybye.worldclimatecontroller.core.PlacementField;

/**
 * Deterministic biome selector driven by climate, placement role, terrain class, generator support, weights and
 * coherent per-descriptor placement fields.
 *
 * <p>
 * Candidates are filtered by role, world type and generator support. Terrain class is matched first with soft
 * transition cost; climate constraints are soft at band/humidity borders, raw temperature range is a hard sub-band edge
 * expressed as a large penalty. If no candidate is fully comfortable the nearest candidates are selected and the
 * result is flagged as an expansion. If the role has no candidates at all the vanilla source biome is returned as a
 * defined fallback (never null). Rare descriptors get a separate coherent pass with low probability and are never
 * silently dropped: when only rare descriptors exist for a role they still participate. Ties resolve by stable key.
 */
public final class BiomeSelector {

    private static final double TEMPERATURE_EDGE_SOFTNESS = 0.08D;
    private static final double HUMIDITY_EDGE_SOFTNESS = 0.10D;
    private static final double CLASS_COST = 0.75D;
    private static final double HARD_TEMPERATURE_PENALTY = 1000.0D;
    private static final double WEIGHT_BIAS = 0.25D;
    private static final double MIN_COMFORT = 0.01D;
    private static final double FALLBACK_EPSILON = 1.0E-4D;
    private static final long RARE_SALT = 0x5EED5EED1234ABCDL;
    private static final double RARE_SCALE_FACTOR = 1.7D;
    private static final double RARE_THRESHOLD = 0.982D;

    private final BiomeCatalog catalog;
    private final GeneratorAdapter adapter;
    private final double biomeRegionSize;

    private final ThreadLocal<Scratch> scratch = new ThreadLocal<Scratch>() {

        @Override
        protected Scratch initialValue() {
            return new Scratch();
        }
    };

    public BiomeSelector(BiomeCatalog catalog, GeneratorAdapter adapter, double biomeRegionSize) {
        this.catalog = catalog;
        this.adapter = adapter;
        this.biomeRegionSize = Math.max(32.0D, biomeRegionSize);
    }

    public BiomeCatalog getCatalog() {
        return catalog;
    }

    public GeneratorAdapter getAdapter() {
        return adapter;
    }

    public double getBiomeRegionSize() {
        return biomeRegionSize;
    }

    public SelectionResult select(PlacementContext context, SelectionMetrics metrics) {
        if (context == null) {
            return SelectionResult.vanillaFallback(null, "null-context");
        }
        BiomeGenBase source = context.getVanillaSource();
        List<BiomeDescriptor> all = catalog.getDescriptors();
        if (all.isEmpty()) {
            SelectionResult fallback = SelectionResult
                .vanillaFallback(fallbackBiome(source, context.getRole()), "empty-catalog");
            if (metrics != null) {
                metrics.record(context, fallback);
            }
            return fallback;
        }
        Scratch s = scratch.get();
        s.ensure(all.size());
        int count = 0;
        int nonRareCount = 0;
        int rareCount = 0;
        for (int i = 0; i < all.size(); i++) {
            BiomeDescriptor descriptor = all.get(i);
            if (descriptor == null || descriptor.getBiome() == null || descriptor.getWeight() <= 0.0D) {
                continue;
            }
            if (!descriptor.hasRole(context.getRole()) || !descriptor.availableFor(context.getWorldTypeId())) {
                continue;
            }
            if (adapter != null && !safeSupportsRole(descriptor.getBiome(), context.getRole())) {
                if (metrics != null) {
                    metrics.recordUnsupported(context.getRole());
                }
                continue;
            }
            Candidate candidate = s.candidates[count];
            if (candidate == null) {
                candidate = new Candidate();
                s.candidates[count] = candidate;
            }
            candidate.descriptor = descriptor;
            candidate.classCost = context.getRole() == BiomeRole.LAND ? context.getTerrainClass()
                .transitionCost(descriptor.getTerrainClass()) : 0;
            candidate.climatePenalty = climatePenalty(descriptor, context);
            candidate.totalPenalty = candidate.climatePenalty + candidate.classCost * CLASS_COST;
            count++;
            if (descriptor.isRare()) {
                rareCount++;
            } else {
                nonRareCount++;
            }
        }
        if (count == 0) {
            SelectionResult fallback = SelectionResult
                .vanillaFallback(fallbackBiome(source, context.getRole()), "no-candidates");
            if (metrics != null) {
                metrics.record(context, fallback);
            }
            return fallback;
        }

        // Rare pass: coherent low-probability gate evaluated on the world grid, not per-block white noise.
        boolean rareGate = rareGate(context);
        SelectionResult rareResult = rareCount > 0 ? selectFrom(s, count, true, context, metrics) : null;
        SelectionResult result;
        if (rareResult != null && rareGate) {
            result = rareResult;
        } else {
            SelectionResult normalResult = nonRareCount > 0 ? selectFrom(s, count, false, context, metrics) : null;
            if (normalResult != null) {
                result = normalResult;
            } else if (rareResult != null) {
                result = rareResult;
            } else {
                result = SelectionResult.vanillaFallback(fallbackBiome(source, context.getRole()), "no-candidates");
            }
        }
        if (metrics != null) {
            metrics.record(context, result);
        }
        return result;
    }

    private boolean safeSupportsRole(BiomeGenBase biome, BiomeRole role) {
        if (adapter == null) {
            return true;
        }
        try {
            return adapter.isBiomeSupportedForRole(biome, role);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private SelectionResult selectFrom(Scratch s, int count, boolean rareOnly, PlacementContext context,
        SelectionMetrics metrics) {
        Candidate[] candidates = s.candidates;
        // 1. Find minimum total penalty among matching rarity class.
        double minPenalty = Double.MAX_VALUE;
        for (int i = 0; i < count; i++) {
            Candidate candidate = candidates[i];
            if (candidate.descriptor.isRare() != rareOnly) {
                continue;
            }
            if (candidate.totalPenalty < minPenalty) {
                minPenalty = candidate.totalPenalty;
            }
        }
        if (minPenalty == Double.MAX_VALUE) {
            return null;
        }
        boolean anyComfortable = minPenalty <= 1.0D;
        double threshold = anyComfortable ? 1.0D : minPenalty + FALLBACK_EPSILON;

        // 2. Priority tiers: positive priority is an exclusive owner tier for water roles.
        int maxPriority = 0;
        for (int i = 0; i < count; i++) {
            Candidate candidate = candidates[i];
            if (candidate.descriptor.isRare() != rareOnly) {
                continue;
            }
            if (candidate.totalPenalty <= threshold + FALLBACK_EPSILON) {
                int priority = candidate.descriptor.getPriority();
                if (priority > maxPriority) {
                    maxPriority = priority;
                }
            }
        }

        // 3. Weighted coherent placement field among eligible candidates.
        double maxWeight = 0.0D;
        for (int i = 0; i < count; i++) {
            Candidate candidate = candidates[i];
            if (candidate.descriptor.isRare() != rareOnly) {
                continue;
            }
            if (candidate.totalPenalty > threshold + FALLBACK_EPSILON) {
                continue;
            }
            if (maxPriority > 0 && candidate.descriptor.getPriority() != maxPriority) {
                continue;
            }
            double weight = candidate.descriptor.getWeight();
            if (weight > maxWeight) {
                maxWeight = weight;
            }
        }
        if (maxWeight <= 0.0D) {
            return null;
        }

        Candidate best = null;
        double bestScore = -Double.MAX_VALUE;
        long seed = context.getSeed();
        for (int i = 0; i < count; i++) {
            Candidate candidate = candidates[i];
            BiomeDescriptor descriptor = candidate.descriptor;
            if (descriptor.isRare() != rareOnly) {
                continue;
            }
            if (candidate.totalPenalty > threshold + FALLBACK_EPSILON) {
                continue;
            }
            if (maxPriority > 0 && descriptor.getPriority() != maxPriority) {
                continue;
            }
            double regionSize = Math.max(32.0D, biomeRegionSize * descriptor.getPlacementScale());
            double field = PlacementField.sample(
                seed,
                descriptor.getPlacementSalt(),
                context.getBlockX() / regionSize,
                context.getBlockZ() / regionSize);
            double weightNorm = descriptor.getWeight() / maxWeight;
            double bias = WEIGHT_BIAS * (weightNorm - 1.0D);
            double score = (field + bias) * comfort(candidate.totalPenalty);
            if (best == null || score > bestScore) {
                best = candidate;
                bestScore = score;
            } else if (score == bestScore && descriptor.getStableKey()
                .compareTo(best.descriptor.getStableKey()) < 0) {
                    best = candidate;
                    bestScore = score;
                }
        }
        if (best == null) {
            return null;
        }
        BiomeDescriptor chosen = best.descriptor;
        boolean expandedClass = best.classCost > 0;
        boolean relaxedClimate = best.climatePenalty > 1.0D;
        return new SelectionResult(
            chosen,
            chosen.getBiome(),
            false,
            expandedClass,
            relaxedClimate,
            rareOnly,
            best.classCost,
            best.climatePenalty);
    }

    private boolean rareGate(PlacementContext context) {
        double scale = biomeRegionSize * RARE_SCALE_FACTOR;
        double field = PlacementField.sample(
            context.getSeed() ^ RARE_SALT,
            context.getRole()
                .ordinal() + 1L,
            context.getBlockX() / scale,
            context.getBlockZ() / scale);
        return field >= RARE_THRESHOLD;
    }

    private static double climatePenalty(BiomeDescriptor descriptor, PlacementContext context) {
        double penalty = 0.0D;
        double temperature = context.getTemperature();
        if (temperature < descriptor.getMinTemperature() || temperature > descriptor.getMaxTemperature()) {
            penalty += HARD_TEMPERATURE_PENALTY;
        }
        int band = context.getTemperatureBand();
        if (band < descriptor.getMinTemperatureBand()) {
            double bandMin = ClimateBands.lowerBound(descriptor.getMinTemperatureBand());
            if (temperature < bandMin) {
                penalty += (bandMin - temperature) / TEMPERATURE_EDGE_SOFTNESS;
            }
        } else if (band > descriptor.getMaxTemperatureBand()) {
            double bandMax = ClimateBands.upperBound(descriptor.getMaxTemperatureBand());
            if (temperature > bandMax) {
                penalty += (temperature - bandMax) / TEMPERATURE_EDGE_SOFTNESS;
            }
        }
        double humidity = context.getHumidity();
        if (humidity < descriptor.getMinHumidity()) {
            penalty += (descriptor.getMinHumidity() - humidity) / HUMIDITY_EDGE_SOFTNESS;
        } else if (humidity > descriptor.getMaxHumidity()) {
            penalty += (humidity - descriptor.getMaxHumidity()) / HUMIDITY_EDGE_SOFTNESS;
        }
        return penalty;
    }

    private static double comfort(double penalty) {
        if (penalty <= 1.0D) {
            double k = 1.0D - penalty;
            double value = k * k;
            return value < MIN_COMFORT ? MIN_COMFORT : value;
        }
        double value = 1.0D / (1.0D + penalty);
        return value < MIN_COMFORT ? MIN_COMFORT : value;
    }

    private static BiomeGenBase fallbackBiome(BiomeGenBase source, BiomeRole role) {
        if (source != null) {
            return source;
        }
        if (role == BiomeRole.DEEP_OCEAN) {
            return BiomeGenBase.deepOcean != null ? BiomeGenBase.deepOcean : BiomeGenBase.ocean;
        }
        if (role == BiomeRole.OCEAN) {
            return BiomeGenBase.ocean != null ? BiomeGenBase.ocean : BiomeGenBase.deepOcean;
        }
        if (role == BiomeRole.RIVER) {
            return BiomeGenBase.river != null ? BiomeGenBase.river : BiomeGenBase.plains;
        }
        if (role == BiomeRole.COAST) {
            return BiomeGenBase.beach != null ? BiomeGenBase.beach : BiomeGenBase.plains;
        }
        return BiomeGenBase.plains != null ? BiomeGenBase.plains : BiomeGenBase.forest;
    }

    private static final class Candidate {

        BiomeDescriptor descriptor;
        int classCost;
        double climatePenalty;
        double totalPenalty;
    }

    private static final class Scratch {

        Candidate[] candidates = new Candidate[32];

        void ensure(int size) {
            if (candidates.length < size) {
                Candidate[] expanded = new Candidate[Math.max(size, candidates.length * 2)];
                System.arraycopy(candidates, 0, expanded, 0, candidates.length);
                candidates = expanded;
            }
        }
    }
}
