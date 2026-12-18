package com.marrybye.worldclimatecontroller.api;

/** Immutable preview data request passed to a {@link PreviewDataProvider}. */
public final class PreviewRequest {

    private final long seed;
    private final String providerId;
    private final String context;

    public PreviewRequest(long seed, String providerId, String context) {
        this.seed = seed;
        this.providerId = providerId == null ? "" : providerId;
        this.context = context == null ? "" : context;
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
}
