package com.marrybye.worldclimatecontroller.common.world;

import java.io.File;
import java.io.FileInputStream;

import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import net.minecraft.world.WorldSavedData;
import net.minecraft.world.WorldType;
import net.minecraft.world.storage.MapStorage;

import com.marrybye.worldclimatecontroller.catalog.GeneratorMode;
import com.marrybye.worldclimatecontroller.core.ClimateParams;

/**
 * Persistent per-world WCC data stored via Forge's {@link MapStorage} (save data file
 * {@code data/worldclimatecontroller.dat}). Stores mode, reason, climate algorithm version, generation parameters and
 * catalog hash so loading a world never depends on the current global config.
 */
public final class WccWorldData extends WorldSavedData {

    public static final String DATA_NAME = "worldclimatecontroller";
    public static final int DEFAULT_BIOME_REGION_SIZE = 1600;

    private GeneratorMode mode = GeneratorMode.PASSIVE;
    private String reason = "uninitialized";
    private int algorithmVersion = ClimateParams.CURRENT_ALGORITHM_VERSION;
    private int climateVariation = ClimateParams.DEFAULT_CLIMATE_VARIATION;
    private int biomeRegionSize = DEFAULT_BIOME_REGION_SIZE;
    private String catalogHash = "";
    private boolean explicitWrap;

    /** Required by {@link MapStorage} reflection. */
    public WccWorldData(String mapName) {
        super(mapName);
    }

    public WccWorldData(String mapName, WorldSyncInfo syncInfo) {
        super(mapName);
        setFrom(syncInfo);
    }

    public void setFrom(WorldSyncInfo syncInfo) {
        if (syncInfo == null) {
            return;
        }
        this.mode = syncInfo.getMode();
        this.reason = syncInfo.getReason();
        this.algorithmVersion = syncInfo.getAlgorithmVersion();
        this.climateVariation = syncInfo.getClimateVariation();
        this.biomeRegionSize = syncInfo.getBiomeRegionSize();
        this.catalogHash = syncInfo.getCatalogHash();
        this.explicitWrap = syncInfo.isExplicitWrap();
    }

    public GeneratorMode getMode() {
        return mode == null ? GeneratorMode.PASSIVE : mode;
    }

    public void setMode(GeneratorMode mode) {
        this.mode = mode == null ? GeneratorMode.PASSIVE : mode;
    }

    public String getReason() {
        return reason == null ? "" : reason;
    }

    public void setReason(String reason) {
        this.reason = reason == null ? "" : reason;
    }

    public int getAlgorithmVersion() {
        return algorithmVersion;
    }

    public void setAlgorithmVersion(int algorithmVersion) {
        this.algorithmVersion = algorithmVersion <= 0 ? ClimateParams.CURRENT_ALGORITHM_VERSION : algorithmVersion;
    }

    public int getClimateVariation() {
        return climateVariation;
    }

    public void setClimateVariation(int climateVariation) {
        this.climateVariation = ClimateParams.clampVariation(climateVariation);
    }

    public int getBiomeRegionSize() {
        return biomeRegionSize;
    }

    public void setBiomeRegionSize(int biomeRegionSize) {
        this.biomeRegionSize = Math.max(100, Math.min(4000, biomeRegionSize));
    }

    public String getCatalogHash() {
        return catalogHash == null ? "" : catalogHash;
    }

    public void setCatalogHash(String catalogHash) {
        this.catalogHash = catalogHash == null ? "" : catalogHash;
    }

    public boolean isExplicitWrap() {
        return explicitWrap;
    }

    public void setExplicitWrap(boolean explicitWrap) {
        this.explicitWrap = explicitWrap;
    }

    public ClimateParams getClimateParams() {
        return new ClimateParams(algorithmVersion, climateVariation);
    }

    public WorldSyncInfo toSyncInfo(long seed, WorldType worldType) {
        return new WorldSyncInfo(
            seed,
            worldType == null ? "default" : worldType.getWorldTypeName(),
            mode,
            algorithmVersion,
            climateVariation,
            biomeRegionSize,
            catalogHash,
            reason,
            explicitWrap);
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        if (tag == null) {
            return;
        }
        this.mode = GeneratorMode.parse(tag.getString("mode"), GeneratorMode.PASSIVE);
        this.reason = tag.hasKey("reason") ? tag.getString("reason") : "loaded";
        this.algorithmVersion = tag.hasKey("algorithmVersion") ? tag.getInteger("algorithmVersion")
            : ClimateParams.CURRENT_ALGORITHM_VERSION;
        if (this.algorithmVersion <= 0) {
            this.algorithmVersion = ClimateParams.CURRENT_ALGORITHM_VERSION;
        }
        this.climateVariation = tag.hasKey("climateVariation")
            ? ClimateParams.clampVariation(tag.getInteger("climateVariation"))
            : ClimateParams.DEFAULT_CLIMATE_VARIATION;
        this.biomeRegionSize = tag.hasKey("biomeRegionSize") ? tag.getInteger("biomeRegionSize")
            : DEFAULT_BIOME_REGION_SIZE;
        this.biomeRegionSize = Math.max(100, Math.min(4000, this.biomeRegionSize));
        this.catalogHash = tag.hasKey("catalogHash") ? tag.getString("catalogHash") : "";
        this.explicitWrap = tag.getBoolean("explicitWrap");
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        if (tag == null) {
            return;
        }
        tag.setString("mode", getMode().name());
        tag.setString("reason", getReason());
        tag.setInteger("algorithmVersion", getAlgorithmVersion());
        tag.setInteger("climateVariation", getClimateVariation());
        tag.setInteger("biomeRegionSize", getBiomeRegionSize());
        tag.setString("catalogHash", getCatalogHash());
        tag.setBoolean("explicitWrap", isExplicitWrap());
    }

    public static WccWorldData loadOrCreate(World world) {
        if (world == null || world.mapStorage == null) {
            return null;
        }
        WccWorldData data = (WccWorldData) world.mapStorage.loadData(WccWorldData.class, DATA_NAME);
        if (data != null) {
            return data;
        }
        data = new WccWorldData(DATA_NAME);
        world.mapStorage.setData(DATA_NAME, data);
        return data;
    }

    public static WccWorldData load(World world) {
        if (world == null || world.mapStorage == null) {
            return null;
        }
        return (WccWorldData) world.mapStorage.loadData(WccWorldData.class, DATA_NAME);
    }

    /**
     * Reads saved WCC data directly from the world save directory before any World object exists (used at
     * {@code FMLServerAboutToStartEvent} to arm layer generation before the first WorldChunkManager is constructed).
     */
    public static WccWorldData readFromFile(File worldDir) {
        if (worldDir == null) {
            return null;
        }
        File file = new File(new File(worldDir, "data"), DATA_NAME + ".dat");
        if (!file.isFile()) {
            return null;
        }
        FileInputStream stream = null;
        try {
            stream = new FileInputStream(file);
            NBTTagCompound root = CompressedStreamTools.readCompressed(stream);
            if (root == null || !root.hasKey("data", 10)) {
                return null;
            }
            WccWorldData data = new WccWorldData(DATA_NAME);
            data.readFromNBT(root.getCompoundTag("data"));
            return data;
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (stream != null) {
                try {
                    stream.close();
                } catch (Throwable ignored) {}
            }
        }
    }
}
