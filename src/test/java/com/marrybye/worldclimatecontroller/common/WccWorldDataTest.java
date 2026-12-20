package com.marrybye.worldclimatecontroller.common;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.FileOutputStream;

import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.WorldType;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import com.marrybye.worldclimatecontroller.catalog.GeneratorMode;
import com.marrybye.worldclimatecontroller.common.world.WccWorldData;
import com.marrybye.worldclimatecontroller.common.world.WorldSyncInfo;

public class WccWorldDataTest {

    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void nbtRoundTripPreservesModeAlgorithmParamsAndCatalogHash() {
        WorldSyncInfo info = new WorldSyncInfo(
            123456L,
            "largeBiomes",
            GeneratorMode.WRAP,
            7,
            40,
            2200,
            "abc123",
            "new-world",
            true);
        WccWorldData data = new WccWorldData(WccWorldData.DATA_NAME, info);
        NBTTagCompound tag = new NBTTagCompound();
        data.writeToNBT(tag);
        WccWorldData loaded = new WccWorldData(WccWorldData.DATA_NAME);
        loaded.readFromNBT(tag);
        assertEquals(GeneratorMode.WRAP, loaded.getMode());
        assertEquals("new-world", loaded.getReason());
        assertEquals(7, loaded.getAlgorithmVersion());
        assertEquals(40, loaded.getClimateVariation());
        assertEquals(2200, loaded.getBiomeRegionSize());
        assertEquals("abc123", loaded.getCatalogHash());
        assertTrue(loaded.isExplicitWrap());
        WorldSyncInfo roundTrip = loaded.toSyncInfo(123456L, WorldType.LARGE_BIOMES);
        assertEquals(info.getWorldTypeId(), roundTrip.getWorldTypeId());
        assertEquals(info.getMode(), roundTrip.getMode());
        assertEquals(info.getAlgorithmVersion(), roundTrip.getAlgorithmVersion());
        assertEquals(info.getClimateVariation(), roundTrip.getClimateVariation());
        assertEquals(info.getBiomeRegionSize(), roundTrip.getBiomeRegionSize());
        assertEquals(info.getCatalogHash(), roundTrip.getCatalogHash());
        assertEquals(info.getReason(), roundTrip.getReason());
        assertEquals(info.isExplicitWrap(), roundTrip.isExplicitWrap());
    }

    @Test
    public void missingOrCorruptDataDefaultsSafelyToPassive() {
        WccWorldData data = new WccWorldData(WccWorldData.DATA_NAME);
        data.readFromNBT(new NBTTagCompound());
        assertEquals(GeneratorMode.PASSIVE, data.getMode());
        assertEquals(25, data.getClimateVariation());
        assertEquals(1600, data.getBiomeRegionSize());
        assertFalse(data.isExplicitWrap());
        assertEquals(0, data.getAlgorithmVersion() > 0 ? 0 : 1);

        assertNull(WccWorldData.readFromFile(temporaryFolder.getRoot()));

        File dataDir = new File(temporaryFolder.getRoot(), "data");
        dataDir.mkdirs();
        File dataFile = new File(dataDir, WccWorldData.DATA_NAME + ".dat");
        try {
            FileOutputStream out = new FileOutputStream(dataFile);
            try {
                out.write(new byte[] { 1, 2, 3, 4 });
            } finally {
                out.close();
            }
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        assertNull(
            "Corrupt data file must not crash and must be treated as missing",
            WccWorldData.readFromFile(temporaryFolder.getRoot()));
    }

    @Test
    public void readsSavedDataFileBeforeWorldExists() throws Exception {
        WorldSyncInfo info = new WorldSyncInfo(
            99L,
            "default",
            GeneratorMode.PASSIVE,
            1,
            10,
            900,
            "hash",
            "existing-world-without-wcc-data",
            false);
        WccWorldData data = new WccWorldData(WccWorldData.DATA_NAME, info);
        NBTTagCompound root = new NBTTagCompound();
        NBTTagCompound payload = new NBTTagCompound();
        data.writeToNBT(payload);
        root.setTag("data", payload);
        File dataDir = new File(temporaryFolder.getRoot(), "data");
        dataDir.mkdirs();
        File dataFile = new File(dataDir, WccWorldData.DATA_NAME + ".dat");
        FileOutputStream out = new FileOutputStream(dataFile);
        try {
            CompressedStreamTools.writeCompressed(root, out);
        } finally {
            out.close();
        }
        WccWorldData loaded = WccWorldData.readFromFile(temporaryFolder.getRoot());
        assertNotNull(loaded);
        assertEquals(GeneratorMode.PASSIVE, loaded.getMode());
        assertEquals(10, loaded.getClimateVariation());
        assertEquals(900, loaded.getBiomeRegionSize());
        assertEquals("existing-world-without-wcc-data", loaded.getReason());
    }

    @Test
    public void syncInfoByteBufRoundTrip() {
        WorldSyncInfo info = new WorldSyncInfo(
            5L,
            "amplified",
            GeneratorMode.NATIVE,
            2,
            75,
            4000,
            "deadbeef",
            "native-test",
            false);
        io.netty.buffer.UnpooledByteBufAllocator allocator = io.netty.buffer.UnpooledByteBufAllocator.DEFAULT;
        io.netty.buffer.ByteBuf buf = allocator.buffer();
        try {
            info.writeTo(buf);
            WorldSyncInfo read = WorldSyncInfo.readFrom(buf);
            assertEquals(info.getSeed(), read.getSeed());
            assertEquals(info.getWorldTypeId(), read.getWorldTypeId());
            assertEquals(info.getMode(), read.getMode());
            assertEquals(info.getAlgorithmVersion(), read.getAlgorithmVersion());
            assertEquals(info.getClimateVariation(), read.getClimateVariation());
            assertEquals(info.getBiomeRegionSize(), read.getBiomeRegionSize());
            assertEquals(info.getCatalogHash(), read.getCatalogHash());
            assertEquals(info.getReason(), read.getReason());
            assertEquals(info.isExplicitWrap(), read.isExplicitWrap());
        } finally {
            buf.release();
        }
    }
}
