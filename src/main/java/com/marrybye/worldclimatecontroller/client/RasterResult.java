package com.marrybye.worldclimatecontroller.client;

/** Immutable generated preview raster pixels (ARGB) and its request sequence number. */
public final class RasterResult {

    public final long sequence;
    public final RasterRequest request;
    public final int[] pixels;

    public RasterResult(long sequence, RasterRequest request, int[] pixels) {
        this.sequence = sequence;
        this.request = request;
        this.pixels = pixels;
    }
}
