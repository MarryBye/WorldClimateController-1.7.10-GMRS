package com.marrybye.worldclimatecontroller.api;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.Collections;

import net.minecraft.world.biome.BiomeGenBase;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import com.marrybye.worldclimatecontroller.Config;
import com.marrybye.worldclimatecontroller.catalog.BiomeCatalog;
import com.marrybye.worldclimatecontroller.catalog.BiomeCatalogBuilder;
import com.marrybye.worldclimatecontroller.client.BiomeColorService;
import com.marrybye.worldclimatecontroller.compat.CompatBridges;
import com.marrybye.worldclimatecontroller.core.ClimateMap;
import com.marrybye.worldclimatecontroller.core.ClimateParams;

/** Verifies that the legacy public API is backed by the canonical core/catalog stack. */
public class WorldClimateCompatibilityTest {

    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Before
    public void setUp() {
        com.marrybye.worldclimatecontroller.catalog.BiomeRegistry.clear();
        BiomeRegistry.clear();
        CompatBridges.clearCache();
    }

    @After
    public void tearDown() {
        com.marrybye.worldclimatecontroller.catalog.BiomeRegistry.clear();
        BiomeRegistry.clear();
    }

    @Test
    public void legacyDescriptorIsMirroredIntoCanonicalCatalogAndSelection() throws Exception {
        BiomeDescriptor legacy = new BiomeDescriptor(BiomeGenBase.plains, "compat-test").roles(BiomeRole.LAND)
            .temperatureBand(ClimateBands.BAND_TEMPERATE)
            .weight(0.75F)
            .placementScale(1.5F)
            .profile("compat-test:plains_profile")
            .grassColor(0x123456)
            .foliageColor(0x234567)
            .waterColor(0x345678)
            .worldTypes("rwg");
        BiomeRegistry.register(legacy);

        assertEquals(
            1,
            BiomeRegistry.descriptors()
                .size());
        assertSame(
            legacy,
            BiomeRegistry.descriptors()
                .get(0));

        BiomeCatalog catalog = BiomeCatalogBuilder.build(temporaryFolder.getRoot(), Collections.emptyList());
        com.marrybye.worldclimatecontroller.catalog.BiomeDescriptor canonical = catalog
            .getDescriptor(BiomeGenBase.plains);
        assertNotNull(canonical);
        assertEquals("compat-test", canonical.getOwner());
        assertEquals("compat-test:plains_profile", canonical.getProfileKey());
        assertEquals(0.75D, canonical.getWeight(), 1.0E-6D);
        assertEquals(1.5D, canonical.getPlacementScale(), 1.0E-6D);
        assertEquals(0x123456, canonical.getGrassColor());
        assertTrue(
            catalog.find("compat-test:plains") != null || canonical.getNormalizedKey()
                .contains("plains"));

        Config.biomeTintsEnabled = true;
        assertEquals(0x123456, BiomeColorService.descriptorColor(BiomeColorService.TYPE_GRASS, BiomeGenBase.plains));
        assertEquals(0x234567, BiomeColorService.descriptorColor(BiomeColorService.TYPE_FOLIAGE, BiomeGenBase.plains));
        assertEquals(0x345678, BiomeColorService.descriptorColor(BiomeColorService.TYPE_WATER, BiomeGenBase.plains));

        PlacementContext context = new PlacementContext(
            12345L,
            "rwg",
            BiomeRole.LAND,
            10,
            20,
            0.0F,
            0.0F,
            PlacementContext.UNKNOWN_HEIGHT);
        BiomeDescriptor selected = BiomeSelectionEngine.select(context);
        assertNotNull(selected);
        assertSame(legacy, selected);
        assertEquals("compat-test:plains_profile", selected.getProfileKey());
    }

    @Test
    public void legacyClimateFacadeMatchesCanonicalClimateMap() {
        long seed = 12345L;
        int variation = 25;
        WorldClimate legacy = WorldClimate.forSeed(seed, variation);
        ClimateMap canonical = new ClimateMap(
            seed,
            0,
            new ClimateParams(ClimateParams.CURRENT_ALGORITHM_VERSION, variation));
        try {
            assertEquals(seed, legacy.getSeed());
            assertEquals(variation, legacy.getVariation());
            int[][] probes = { { 0, 0 }, { 1234, -987 }, { -20000, 15000 }, { 400000, -300000 } };
            for (int[] probe : probes) {
                int x = probe[0];
                int z = probe[1];
                float expectedTemp = (float) canonical.getTemperature(x, z);
                float expectedHum = (float) canonical.getHumidity(x, z);
                assertEquals(expectedTemp, legacy.getTemperature(x, z), 0.0F);
                assertEquals(expectedHum, legacy.getHumidity(x, z), 0.0F);
                assertEquals(
                    expectedTemp,
                    legacy.getModel()
                        .getTemperature(x, z),
                    0.0F);
                assertEquals(
                    expectedHum,
                    legacy.getModel()
                        .getHumidity(x, z),
                    0.0F);
                float[] sample = new float[2];
                legacy.sampleClimate(x, z, sample);
                assertEquals(expectedTemp, sample[0], 0.0F);
                assertEquals(expectedHum, sample[1], 0.0F);
                assertEquals(
                    com.marrybye.worldclimatecontroller.core.ClimateBands
                        .temperatureBand(canonical.getTemperature(x, z)),
                    legacy.getTemperatureBand(x, z));
            }
        } finally {
            canonical.close();
        }
    }
}
