package com.marrybye.worldclimatecontroller.api;

import com.marrybye.worldclimatecontroller.common.world.WorldSyncInfo;

/** Immutable preview data request passed to a {@link PreviewDataProvider}. */
public final class PreviewRequest {

    private final long seed;
    private final String providerId;
    private final String context;
    private final WorldSyncInfo worldInfo;

    public PreviewRequest(long seed, String providerId, String context) {
        this(seed, providerId, context, null);
    }

    public PreviewRequest(long seed, String providerId, String context, WorldSyncInfo worldInfo) {
        this.seed = seed;
        this.providerId = providerId == null ? "" : providerId;
        this.context = context == null ? "" : context;
        this.worldInfo = worldInfo;
    }

    public long getSeed() {
        return seed;
    }

    public String getProviderId() {
        return providerId;
    }

    /** Provider-specific server context token, empty when none is needed. */
    public String getContext() {
        return context;
    }

    /** Server-synchronized WCC world snapshot, or null for standalone create-world previews. */
    public WorldSyncInfo getWorldInfo() {
        return worldInfo;
    }
}
