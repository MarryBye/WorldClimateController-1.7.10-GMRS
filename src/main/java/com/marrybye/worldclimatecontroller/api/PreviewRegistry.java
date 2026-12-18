package com.marrybye.worldclimatecontroller.api;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/** Registry of optional preview data providers consumed by {@code /wcc_preview}. */
public final class PreviewRegistry {

    private static final Map<String, PreviewDataProvider> BY_ID = new ConcurrentHashMap<String, PreviewDataProvider>();
    private static final List<PreviewDataProvider> PROVIDERS = new CopyOnWriteArrayList<PreviewDataProvider>();

    private PreviewRegistry() {}

    public static void register(PreviewDataProvider provider) {
        if (provider == null || provider.getId() == null
            || provider.getId()
                .isEmpty()) {
            return;
        }
        BY_ID.put(provider.getId(), provider);
        for (int i = 0; i < PROVIDERS.size(); i++) {
            if (provider.getId()
                .equals(
                    PROVIDERS.get(i)
                        .getId())) {
                PROVIDERS.set(i, provider);
                return;
            }
        }
        PROVIDERS.add(provider);
    }

    public static PreviewDataProvider get(String id) {
        return id == null ? null : BY_ID.get(id);
    }

    public static PreviewDataProvider providerForWorldType(String worldTypeName) {
        if (worldTypeName == null || worldTypeName.isEmpty()) {
            return null;
        }
        for (PreviewDataProvider provider : PROVIDERS) {
            if (provider != null && provider.matchesWorldType(worldTypeName)) {
                return provider;
            }
        }
        return null;
    }

    public static Collection<PreviewDataProvider> providers() {
        return Collections.unmodifiableList(new ArrayList<PreviewDataProvider>(PROVIDERS));
    }
}
