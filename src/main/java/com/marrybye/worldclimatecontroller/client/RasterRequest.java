package com.marrybye.worldclimatecontroller.client;

/** Immutable world-anchored preview raster request. */
public final class RasterRequest {

    public final double centerBlockX;
    public final double centerBlockZ;
    public final double blocksPerPixel;
    public final int width;
    public final int height;
    public final PreviewMode mode;

    public RasterRequest(double centerBlockX, double centerBlockZ, double blocksPerPixel, int width, int height,
        PreviewMode mode) {
        this.centerBlockX = centerBlockX;
        this.centerBlockZ = centerBlockZ;
        this.blocksPerPixel = Math.max(0.25D, blocksPerPixel);
        this.width = Math.max(1, width);
        this.height = Math.max(1, height);
        this.mode = mode == null ? PreviewMode.RELIEF : mode;
    }

    public int blockX(int pixelX) {
        double value = centerBlockX + (pixelX - width / 2.0D + 0.5D) * blocksPerPixel;
        return clamp(value);
    }

    public int blockZ(int pixelY) {
        double value = centerBlockZ + (pixelY - height / 2.0D + 0.5D) * blocksPerPixel;
        return clamp(value);
    }

    public double pixelXForBlock(double blockX) {
        return (blockX - centerBlockX) / blocksPerPixel + width / 2.0D - 0.5D;
    }

    public double pixelZForBlock(double blockZ) {
        return (blockZ - centerBlockZ) / blocksPerPixel + height / 2.0D - 0.5D;
    }

    private static int clamp(double value) {
        if (value > 29000000.0D) {
            return 29000000;
        }
        if (value < -29000000.0D) {
            return -29000000;
        }
        return (int) Math.floor(value);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof RasterRequest)) {
            return false;
        }
        RasterRequest that = (RasterRequest) other;
        return Double.compare(centerBlockX, that.centerBlockX) == 0
            && Double.compare(centerBlockZ, that.centerBlockZ) == 0
            && Double.compare(blocksPerPixel, that.blocksPerPixel) == 0
            && width == that.width
            && height == that.height
            && mode == that.mode;
    }

    @Override
    public int hashCode() {
        int result = Double.hashCode(centerBlockX);
        result = 31 * result + Double.hashCode(centerBlockZ);
        result = 31 * result + Double.hashCode(blocksPerPixel);
        result = 31 * result + width;
        result = 31 * result + height;
        result = 31 * result + (mode == null ? 0 : mode.hashCode());
        return result;
    }
}
