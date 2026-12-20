package com.marrybye.worldclimatecontroller.catalog;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.Charset;
import java.util.Collections;
import java.util.List;

import net.minecraft.world.biome.BiomeGenBase;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import com.marrybye.worldclimatecontroller.compat.CompatBridges;
import com.marrybye.worldclimatecontroller.core.ClimateBands;

public class BiomeCatalogAndJsonTest {

    private static final BiomeGenBase TEST_BIOME = createTestBiome(210, "wcc_test_alpha");

    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    private static BiomeGenBase createTestBiome(int id, String name) {
        BiomeGenBase existing = BiomeGenBase.getBiome(id);
        if (existing != null) {
            return existing;
        }
        return new net.minecraft.world.biome.BiomeGenPlains(id).setBiomeName(name);
    }

    @Before
    public void setUp() {
        BiomeRegistry.clear();
        CompatBridges.clearCache();
    }

    @After
    public void tearDown() {
        BiomeRegistry.clear();
        CompatBridges.clearCache();
    }

    @Test
    public void autoDescriptorsApproximateBuiltinVanillaDescriptors() {
        List<BiomeDescriptor> auto = new AutoDescriptorSource().collect();
        BiomeDescriptor ocean = find(auto, BiomeGenBase.ocean);
        BiomeDescriptor deep = find(auto, BiomeGenBase.deepOcean);
        BiomeDescriptor river = find(auto, BiomeGenBase.river);
        BiomeDescriptor beach = find(auto, BiomeGenBase.beach);
        BiomeDescriptor plains = find(auto, BiomeGenBase.plains);
        BiomeDescriptor desert = find(auto, BiomeGenBase.desert);
        BiomeDescriptor ice = find(auto, BiomeGenBase.icePlains);
        BiomeDescriptor forest = find(auto, BiomeGenBase.forest);
        BiomeDescriptor hills = find(auto, BiomeGenBase.extremeHills);
        BiomeDescriptor swamp = find(auto, BiomeGenBase.swampland);
        BiomeDescriptor test = find(auto, TEST_BIOME);

        assertNotNull(ocean);
        assertNotNull(deep);
        assertNotNull(river);
        assertNotNull(beach);
        assertNotNull(plains);
        assertNotNull(desert);
        assertNotNull(ice);
        assertNotNull(forest);
        assertNotNull(hills);
        assertNotNull(swamp);
        assertNotNull(test);

        assertTrue(ocean.hasRole(BiomeRole.OCEAN));
        assertTrue(deep.hasRole(BiomeRole.DEEP_OCEAN));
        assertTrue(river.hasRole(BiomeRole.RIVER));
        assertTrue(beach.hasRole(BiomeRole.COAST));

        assertContainsBand(plains, ClimateBands.BAND_TEMPERATE);
        assertContainsBand(desert, ClimateBands.BAND_HOT);
        assertContainsBand(ice, ClimateBands.BAND_FROZEN);
        assertContainsBand(forest, ClimateBands.BAND_TEMPERATE);
        assertContainsBand(hills, ClimateBands.BAND_COLD);
        assertContainsBand(swamp, ClimateBands.BAND_TEMPERATE);

        assertEquals(DescriptorProvenance.AUTO, test.getProvenance());
        assertEquals(Confidence.LOW, test.getConfidence());
        assertTrue(test.getWeight() > 0.0D && test.getWeight() <= 0.5D);
        assertEquals(TerrainClass.PLAINS, test.getTerrainClass());

        // Compare auto descriptors with built-in vanilla descriptors for key biomes.
        List<BiomeDescriptor> builtin = VanillaDescriptors.build();
        BiomeDescriptor builtinPlains = find(builtin, BiomeGenBase.plains);
        BiomeDescriptor builtinDesert = find(builtin, BiomeGenBase.desert);
        BiomeDescriptor builtinIce = find(builtin, BiomeGenBase.icePlains);
        assertNotNull(builtinPlains);
        assertNotNull(builtinDesert);
        assertNotNull(builtinIce);
        assertEquals(builtinPlains.getTerrainClass(), plains.getTerrainClass());
        assertEquals(builtinDesert.getTerrainClass(), desert.getTerrainClass());
        assertEquals(builtinIce.getTerrainClass(), ice.getTerrainClass());
        assertTrue(
            "Auto plains band range should include built-in temperate band",
            plains.getMinTemperatureBand() <= builtinPlains.getMinTemperatureBand()
                && plains.getMaxTemperatureBand() >= builtinPlains.getMaxTemperatureBand());
        assertTrue(
            "Auto desert band range should include built-in hot band",
            desert.getMinTemperatureBand() <= builtinDesert.getMinTemperatureBand()
                && desert.getMaxTemperatureBand() >= builtinDesert.getMaxTemperatureBand());
        assertTrue(
            "Auto icePlains band range should include built-in frozen band",
            ice.getMinTemperatureBand() <= builtinIce.getMinTemperatureBand()
                && ice.getMaxTemperatureBand() >= builtinIce.getMaxTemperatureBand());
    }

    @Test
    public void vanillaCatalogContainsAllOverworldBiomesAndAutoCoversModdedBiome() {
        BiomeCatalog catalog = BiomeCatalogBuilder.build(temporaryFolder.getRoot(), Collections.emptyList());
        assertNotNull(catalog.getDescriptor(BiomeGenBase.plains));
        assertNotNull(catalog.getDescriptor(BiomeGenBase.deepOcean));
        assertNotNull(catalog.getDescriptor(BiomeGenBase.frozenOcean));
        assertNotNull(catalog.getDescriptor(BiomeGenBase.desert));
        assertNotNull(catalog.getDescriptor(BiomeGenBase.icePlains));
        assertEquals(
            DescriptorProvenance.BRIDGE,
            catalog.getDescriptor(BiomeGenBase.plains)
                .getProvenance());
        assertTrue(
            catalog.getStats()
                .getAccepted() > 40);
        assertTrue(
            catalog.getStats()
                .getAccepted(DescriptorProvenance.BRIDGE) > 40);
        assertNull(catalog.getDescriptor(BiomeGenBase.hell));
        assertNull(catalog.getDescriptor(BiomeGenBase.sky));

        BiomeDescriptor modded = catalog.getDescriptor(TEST_BIOME);
        assertNotNull(modded);
        assertEquals(DescriptorProvenance.AUTO, modded.getProvenance());
        assertEquals("auto:wcc_test_alpha", modded.getNormalizedKey());
        assertTrue(
            catalog.getStats()
                .getAccepted(DescriptorProvenance.AUTO) >= 1);
        assertFalse(
            catalog.getHash()
                .isEmpty());
        assertTrue(
            catalog.getStats()
                .getMissingDescriptors()
                .isEmpty());
    }

    @Test
    public void explicitApiRegistrationBeatsBridgeAndJsonBeatsApi() throws Exception {
        BiomeDescriptor apiDescriptor = BiomeDescriptor.builder(BiomeGenBase.plains, "testmod")
            .key("testmod:plains_override")
            .roles(BiomeRole.LAND)
            .temperatureBands(ClimateBands.BAND_COLD, ClimateBands.BAND_WARM)
            .weight(0.33D)
            .provenance(DescriptorProvenance.API)
            .build();
        BiomeRegistry.register(apiDescriptor);

        BiomeCatalog apiCatalog = BiomeCatalogBuilder.build(temporaryFolder.getRoot(), Collections.emptyList());
        BiomeDescriptor plains = apiCatalog.getDescriptor(BiomeGenBase.plains);
        assertEquals(DescriptorProvenance.API, plains.getProvenance());
        assertEquals("testmod", plains.getOwner());
        assertEquals(0.33D, plains.getWeight(), 0.0D);

        writeJson(
            "{\"biomes\":[{\"id\":\"minecraft:plains\",\"weight\":0.77,\"temperatureBands\":[\"WARM\"],\"rare\":true}]}");
        BiomeCatalog jsonCatalog = BiomeCatalogBuilder.build(temporaryFolder.getRoot(), Collections.emptyList());
        plains = jsonCatalog.getDescriptor(BiomeGenBase.plains);
        assertEquals(DescriptorProvenance.JSON, plains.getProvenance());
        assertEquals(0.77D, plains.getWeight(), 0.0D);
        assertEquals(ClimateBands.BAND_WARM, plains.getMinTemperatureBand());
        assertEquals(ClimateBands.BAND_WARM, plains.getMaxTemperatureBand());
        assertTrue(plains.isRare());
        assertEquals(Confidence.HIGH, plains.getConfidence());
        assertEquals(
            1,
            jsonCatalog.getStats()
                .getJsonApplied());
    }

    @Test
    public void jsonOverridesApplyDisableAndWarnOnUnknownFieldsAndCorruption() throws Exception {
        writeJson(
            "{" + "\"formatVersion\":1,"
                + "\"biomes\":["
                + "{\"id\":\"minecraft:plains\",\"weight\":0.42,\"rare\":true,"
                + "\"temperatureBands\":[\"WARM\",\"HOT\"],\"humidity\":[-0.6,0.6],"
                + "\"terrainClass\":\"HILLS\",\"enabled\":true,\"unknownField\":123},"
                + "{\"id\":\"name:Desert\",\"enabled\":false},"
                + "{\"id\":\"minecraft:missing_biome\",\"weight\":1.0},"
                + "{\"id\":\"minecraft:forest\",\"temperatureRange\":[-0.9,0.9],"
                + "\"placementScale\":2.5,\"worldTypes\":[\"default\"],\"priority\":0}"
                + "]}");
        BiomeCatalog catalog = BiomeCatalogBuilder.build(temporaryFolder.getRoot(), Collections.emptyList());
        BiomeDescriptor plains = catalog.getDescriptor(BiomeGenBase.plains);
        assertNotNull(plains);
        assertEquals(DescriptorProvenance.JSON, plains.getProvenance());
        assertEquals(0.42D, plains.getWeight(), 0.0D);
        assertTrue(plains.isRare());
        assertEquals(ClimateBands.BAND_WARM, plains.getMinTemperatureBand());
        assertEquals(ClimateBands.BAND_HOT, plains.getMaxTemperatureBand());
        assertEquals(-0.6D, plains.getMinHumidity(), 0.0D);
        assertEquals(0.6D, plains.getMaxHumidity(), 0.0D);
        assertEquals(TerrainClass.HILLS, plains.getTerrainClass());
        assertNull("Desert must be excluded by enabled:false", catalog.getDescriptor(BiomeGenBase.desert));
        assertTrue(
            catalog.getStats()
                .getDisabledDescriptors()
                .size() >= 1);
        BiomeDescriptor forest = catalog.getDescriptor(BiomeGenBase.forest);
        assertNotNull(forest);
        assertEquals(-0.9D, forest.getMinTemperature(), 0.0D);
        assertEquals(0.9D, forest.getMaxTemperature(), 0.0D);
        assertEquals(2.5D, forest.getPlacementScale(), 0.0D);
        assertTrue(forest.availableFor("default"));
        assertFalse(forest.availableFor("largeBiomes"));
        assertEquals(
            3,
            catalog.getStats()
                .getJsonApplied());
        assertEquals(
            1,
            catalog.getStats()
                .getJsonUnmatched());
        assertEquals(
            1,
            catalog.getStats()
                .getRejectedByReason()
                .get("json-unmatched")
                .intValue());
        boolean warned = false;
        for (String warning : catalog.getStats()
            .getWarnings()) {
            if (warning.contains("unknownField")) {
                warned = true;
            }
        }
        assertTrue("Unknown field should produce a warning", warned);

        // Corrupt JSON must not throw and must leave lower-priority descriptors intact.
        writeJson("{ this is not valid json ");
        BiomeCatalog corruptCatalog = BiomeCatalogBuilder.build(temporaryFolder.getRoot(), Collections.emptyList());
        assertNotNull(corruptCatalog.getDescriptor(BiomeGenBase.plains));
        assertEquals(
            DescriptorProvenance.BRIDGE,
            corruptCatalog.getDescriptor(BiomeGenBase.plains)
                .getProvenance());
        assertEquals(
            1,
            corruptCatalog.getStats()
                .getRejectedByReason()
                .get("json-parse-error")
                .intValue());
    }

    @Test
    public void invalidJsonFieldTypesAreIgnoredSafely() throws Exception {
        writeJson(
            "{\"biomes\":[{\"id\":\"minecraft:plains\",\"weight\":\"heavy\",\"roles\":[\"NOT_A_ROLE\"],"
                + "\"temperatureBands\":[\"NOPE\",99],\"humidity\":\"wet\",\"terrainClass\":\"CLIFF\",\"rare\":\"yes\"}]}");
        BiomeCatalog catalog = BiomeCatalogBuilder.build(temporaryFolder.getRoot(), Collections.emptyList());
        BiomeDescriptor plains = catalog.getDescriptor(BiomeGenBase.plains);
        assertNotNull(plains);
        assertEquals(DescriptorProvenance.JSON, plains.getProvenance());
        assertEquals(DescriptorProvenance.JSON, plains.getProvenance());
        // Invalid weight/rare etc. are ignored; defaults from the previous descriptor remain valid.
        assertTrue(plains.getWeight() >= 0.0D);
        assertFalse(plains.isRare());
        assertTrue(
            plains.getRoles()
                .size() >= 1);
        assertEquals(
            1,
            catalog.getStats()
                .getJsonApplied());
    }

    private void writeJson(String content) throws Exception {
        File file = new File(temporaryFolder.getRoot(), JsonOverrides.FILE_NAME);
        Writer writer = new OutputStreamWriter(new FileOutputStream(file), Charset.forName("UTF-8"));
        try {
            writer.write(content);
        } finally {
            writer.close();
        }
    }

    private static BiomeDescriptor find(List<BiomeDescriptor> descriptors, BiomeGenBase biome) {
        for (BiomeDescriptor descriptor : descriptors) {
            if (descriptor.getBiome() == biome) {
                return descriptor;
            }
        }
        return null;
    }

    private static void assertContainsBand(BiomeDescriptor descriptor, int band) {
        assertTrue(
            "Descriptor " + descriptor.getKey() + " should cover band " + band,
            descriptor.getMinTemperatureBand() <= band && descriptor.getMaxTemperatureBand() >= band);
    }
}
