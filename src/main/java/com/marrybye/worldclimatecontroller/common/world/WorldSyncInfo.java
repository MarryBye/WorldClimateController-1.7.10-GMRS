package com.marrybye.worldclimatecontroller.common.world;

import com.marrybye.worldclimatecontroller.catalog.GeneratorMode;
import com.marrybye.worldclimatecontroller.core.ClimateParams;

import cpw.mods.fml.common.network.ByteBufUtils;
import io.netty.buffer.ByteBuf;

/**
 * Immutable world generation snapshot synchronized from server to client (and sent with {@code /wcc_preview}).
 * Contains everything the client needs for API temperature/snow and preview generation: seed, mode, saved algorithm
 * version, generation parameters, world type and catalog hash.
 */
public final class WorldSyncInfo {

    private final long seed;
    private final String worldTypeId;
    private final GeneratorMode mode;
    private final int algorithmVersion;
    private final int climateVariation;
    private final int biomeRegionSize;
    private final String catalogHash;
    private final String reason;
    private final boolean explicitWrap;

    public WorldSyncInfo(long seed, String worldTypeId, GeneratorMode mode, int algorithmVersion, int climateVariation,
        int biomeRegionSize, String catalogHash, String reason, boolean explicitWrap) {
        this.seed = seed;
        this.worldTypeId = worldTypeId == null || worldTypeId.isEmpty() ? "default" : worldTypeId;
        this.mode = mode == null ? GeneratorMode.PASSIVE : mode;
        this.algorithmVersion = algorithmVersion <= 0 ? ClimateParams.CURRENT_ALGORITHM_VERSION : algorithmVersion;
        this.climateVariation = ClimateParams.clampVariation(climateVariation);
        this.biomeRegionSize = Math.max(100, Math.min(4000, biomeRegionSize));
        this.catalogHash = catalogHash == null ? "" : catalogHash;
        this.reason = reason == null ? "" : reason;
        this.explicitWrap = explicitWrap;
    }

    public long getSeed() {
        return seed;
    }

    public String getWorldTypeId() {
        return worldTypeId;
    }

    public GeneratorMode getMode() {
        return mode;
    }

    public int getAlgorithmVersion() {
        return algorithmVersion;
    }

    public int getClimateVariation() {
        return climateVariation;
    }

    public int getBiomeRegionSize() {
        return biomeRegionSize;
    }

    public String getCatalogHash() {
        return catalogHash;
    }

    public String getReason() {
        return reason;
    }

    public boolean isExplicitWrap() {
        return explicitWrap;
    }

    public ClimateParams getClimateParams() {
        return new ClimateParams(algorithmVersion, climateVariation);
    }

    public WorldSyncInfo withModeAndReason(GeneratorMode newMode, String newReason) {
        return new WorldSyncInfo(
            seed,
            worldTypeId,
            newMode,
            algorithmVersion,
            climateVariation,
            biomeRegionSize,
            catalogHash,
            newReason,
            explicitWrap);
    }

    public void writeTo(ByteBuf buf) {
        buf.writeLong(seed);
        ByteBufUtils.writeUTF8String(buf, worldTypeId);
        buf.writeByte(mode.ordinal());
        buf.writeInt(algorithmVersion);
        buf.writeInt(climateVariation);
        buf.writeInt(biomeRegionSize);
        ByteBufUtils.writeUTF8String(buf, catalogHash);
        ByteBufUtils.writeUTF8String(buf, reason);
        buf.writeBoolean(explicitWrap);
    }

    public static WorldSyncInfo readFrom(ByteBuf buf) {
        long seed = buf.readLong();
        String worldType = ByteBufUtils.readUTF8String(buf);
        int modeOrdinal = buf.readUnsignedByte();
        GeneratorMode[] modes = GeneratorMode.values();
        GeneratorMode mode = modes[Math.max(0, Math.min(modes.length - 1, modeOrdinal))];
        int algorithmVersion = buf.readInt();
        int variation = buf.readInt();
        int regionSize = buf.readInt();
        String catalogHash = ByteBufUtils.readUTF8String(buf);
        String reason = ByteBufUtils.readUTF8String(buf);
        boolean explicitWrap = buf.readBoolean();
        return new WorldSyncInfo(
            seed,
            worldType,
            mode,
            algorithmVersion,
            variation,
            regionSize,
            catalogHash,
            reason,
            explicitWrap);
    }

    @Override
    public String toString() {
        return "WorldSyncInfo{seed=" + seed
            + ", worldType='"
            + worldTypeId
            + "', mode="
            + mode
            + ", algorithmVersion="
            + algorithmVersion
            + ", climateVariation="
            + climateVariation
            + ", biomeRegionSize="
            + biomeRegionSize
            + ", catalogHash='"
            + catalogHash
            + "', reason='"
            + reason
            + "', explicitWrap="
            + explicitWrap
            + '}';
    }
}
