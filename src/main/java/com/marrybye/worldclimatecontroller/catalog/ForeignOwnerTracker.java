package com.marrybye.worldclimatecontroller.catalog;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Remembers world type/seed pairs whose {@code WorldTypeEvent.InitBiomeGens} stack was replaced by another mod. The
 * tracker is diagnostic runtime state (not climate map logic); entries are bounded and cleared when the server stops.
 */
public final class ForeignOwnerTracker {

    private static final int LIMIT = 64;
    private static final Map<String, Boolean> FOREIGN = new LinkedHashMap<String, Boolean>(16, 0.75F, true) {

        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) {
            return size() > LIMIT;
        }
    };

    private ForeignOwnerTracker() {}

    public static void recordForeign(long seed, String worldTypeName) {
        synchronized (FOREIGN) {
            FOREIGN.put(key(seed, worldTypeName), Boolean.TRUE);
        }
    }

    public static boolean isForeign(long seed, String worldTypeName) {
        synchronized (FOREIGN) {
            return FOREIGN.containsKey(key(seed, worldTypeName));
        }
    }

    public static void clear() {
        synchronized (FOREIGN) {
            FOREIGN.clear();
        }
    }

    public static String key(long seed, String worldTypeName) {
        return seed + ":" + (worldTypeName == null ? "default" : worldTypeName);
    }
}
