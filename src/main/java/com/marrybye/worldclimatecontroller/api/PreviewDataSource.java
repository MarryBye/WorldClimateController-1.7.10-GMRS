package com.marrybye.worldclimatecontroller.api;

/** Client-safe preview data source for a seed. Sampling may occur on a background worker thread. */
public interface PreviewDataSource {

    /** Samples the terrain column at the given block coordinates. Must be safe for the single preview worker. */
    PreviewColumn sampleColumn(int blockX, int blockZ);

    /** Sea level used to interpret column heights in block Y coordinates. */
    int getSeaLevel();

    /** Releases cached world managers or other resources owned by this source. */
    void close();
}
