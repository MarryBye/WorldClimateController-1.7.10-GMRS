package com.marrybye.worldclimatecontroller.catalog;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/** Optional lock-free selection counters collected by the audit command; the hot generation path passes none. */
public final class SelectionMetrics {

    private final AtomicLong selected = new AtomicLong();
    private final AtomicLong rareSelections = new AtomicLong();
    private final AtomicLong terrainClassExpansions = new AtomicLong();
    private final AtomicLong climateRelaxations = new AtomicLong();
    private final AtomicLong vanillaFallbacks = new AtomicLong();
    private final ConcurrentHashMap<String, AtomicLong> fallbackReasons = new ConcurrentHashMap<String, AtomicLong>();
    private final ConcurrentHashMap<String, AtomicLong> selectedByRole = new ConcurrentHashMap<String, AtomicLong>();

    public void record(PlacementContext context, SelectionResult result) {
        if (result == null) {
            return;
        }
        selected.incrementAndGet();
        if (result.isRareSelection()) {
            rareSelections.incrementAndGet();
        }
        if (result.isExpandedTerrainClass()) {
            terrainClassExpansions.incrementAndGet();
        }
        if (result.isRelaxedClimate()) {
            climateRelaxations.incrementAndGet();
        }
        if (result.isVanillaFallback()) {
            vanillaFallbacks.incrementAndGet();
            increment(fallbackReasons, "vanilla-source");
        }
        if (result.getDescriptor() != null) {
            increment(
                selectedByRole,
                result.getDescriptor()
                    .getPrimaryRole()
                    .name());
        } else if (context != null) {
            increment(
                selectedByRole,
                context.getRole()
                    .name());
        }
    }

    public void recordUnsupported(BiomeRole role) {
        increment(selectedByRole, "unsupported-" + (role == null ? "unknown" : role.name()));
    }

    private static void increment(ConcurrentHashMap<String, AtomicLong> map, String key) {
        AtomicLong value = map.get(key);
        if (value == null) {
            AtomicLong created = new AtomicLong();
            AtomicLong raced = map.putIfAbsent(key, created);
            value = raced == null ? created : raced;
        }
        value.incrementAndGet();
    }

    public long getSelected() {
        return selected.get();
    }

    public long getRareSelections() {
        return rareSelections.get();
    }

    public long getTerrainClassExpansions() {
        return terrainClassExpansions.get();
    }

    public long getClimateRelaxations() {
        return climateRelaxations.get();
    }

    public long getVanillaFallbacks() {
        return vanillaFallbacks.get();
    }

    public Map<String, Long> getFallbackReasons() {
        return snapshot(fallbackReasons);
    }

    public Map<String, Long> getSelectedByRole() {
        return snapshot(selectedByRole);
    }

    private static Map<String, Long> snapshot(ConcurrentHashMap<String, AtomicLong> map) {
        Map<String, Long> result = new LinkedHashMap<String, Long>();
        for (Map.Entry<String, AtomicLong> entry : map.entrySet()) {
            result.put(
                entry.getKey(),
                Long.valueOf(
                    entry.getValue()
                        .get()));
        }
        return Collections.unmodifiableMap(result);
    }
}
