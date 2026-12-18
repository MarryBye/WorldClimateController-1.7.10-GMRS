package com.marrybye.worldclimatecontroller.api;

/** Optional structure marker returned by a preview provider (for example monuments, wrecks, ruins or villages). */
public final class PreviewStructure {

    private final String typeId;
    private final int chunkX;
    private final int chunkZ;
    private final int blockX;
    private final int blockZ;

    public PreviewStructure(String typeId, int chunkX, int chunkZ, int blockX, int blockZ) {
        this.typeId = typeId == null || typeId.isEmpty() ? "structure" : typeId;
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
        this.blockX = blockX;
        this.blockZ = blockZ;
    }

    public String getTypeId() {
        return typeId;
    }

    public int getChunkX() {
        return chunkX;
    }

    public int getChunkZ() {
        return chunkZ;
    }

    public int getBlockX() {
        return blockX;
    }

    public int getBlockZ() {
        return blockZ;
    }
}
