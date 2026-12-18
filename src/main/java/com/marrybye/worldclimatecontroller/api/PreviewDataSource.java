package com.marrybye.worldclimatecontroller.api;

/**
 * Client-safe preview data source for a seed. Samples may be requested from a background worker thread, so
 * implementations must be thread-safe for the single preview worker or confine mutable caches to one call at a time.
 */
public interface PreviewDataSource {

    /** Samples the terrain column at the given block coordinates. */
    PreviewColumn sampleColumn(int blockX, int blockZ);

    /** Sea level used to interpret column heights in block Y coordinates. */
    int getSeaLevel();

    /** Releases cached world managers or other resources owned by this source. */
    void close();
}
