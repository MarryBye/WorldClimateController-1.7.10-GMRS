package com.marrybye.worldclimatecontroller.catalog;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import net.minecraft.world.WorldType;
import net.minecraft.world.biome.BiomeGenBase;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import com.marrybye.worldclimatecontroller.compat.CompatBridges;
import com.marrybye.worldclimatecontroller.core.ClimateBands;

public class BiomeSelectorTest {

    private static final class AllSupportedAdapter implements GeneratorAdapter {

        @Override
        public String getId() {
            return "test-all";
        }

        @Override
        public boolean supports(WorldType type, long seed) {
            return true;
        }

        @Override
        public GeneratorMode preferredMode() {
            return GeneratorMode.WRAP;
        }

        @Override
        public GeneratorProfile profileFor(BiomeGenBase biome) {
            return new GeneratorProfile(BiomeDescriptor.classifyTerrain(biome, BiomeRole.LAND), true, "");
        }

        @Override
        public GeneratorProfile profileFor(BiomeGenBase biome, BiomeRole role) {
            return new GeneratorProfile(BiomeDescriptor.classifyTerrain(biome, role), true, "");
        }

        @Override
        public boolean isBiomeSupportedForRole(BiomeGenBase biome, BiomeRole role) {
            return true;
        }

        @Override
        public Set<BiomeGenBase> supportedBiomes() {
            return Collections.emptySet();
        }

        @Override
        public boolean isForeignOwnerOfBiomeSource(WorldType type, long seed) {
            return false;
        }
    }

    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    private BiomeGenBase frozen;
    private BiomeGenBase hot;
    private BiomeGenBase plains;
    private BiomeGenBase mountains;
    private BiomeGenBase oceanLow;
    private BiomeGenBase oceanHigh;

    private static BiomeGenBase biome(int id, String name) {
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
        frozen = biome(211, "wcc_test_frozen");
        hot = biome(212, "wcc_test_hot");
        plains = biome(213, "wcc_test_plains");
        mountains = biome(214, "wcc_test_mountains");
        oceanLow = biome(215, "wcc_test_ocean_low");
        oceanHigh = biome(216, "wcc_test_ocean_high");
    }

    @After
    public void tearDown() {
        BiomeRegistry.clear();
        CompatBridges.clearCache();
    }

    private BiomeSelector selector(List<BiomeDescriptor> descriptors, GeneratorAdapter adapter) {
        return new BiomeSelector(new BiomeCatalog(descriptors, new CatalogStats.Builder().build()), adapter, 1600.0D);
    }

    private static PlacementContext context(String worldType, BiomeRole role, TerrainClass terrainClass, int x, int z,
        double temperature, double humidity, BiomeGenBase source) {
        return new PlacementContext(123456L, 0, worldType, role, terrainClass, x, z, temperature, humidity, source);
    }

    @Test
    public void selectsMatchingTemperatureBandAndTerrainClass() {
        List<BiomeDescriptor> descriptors = new ArrayList<BiomeDescriptor>();
        descriptors.add(
            BiomeDescriptor.builder(frozen, "test")
                .roles(BiomeRole.LAND)
                .terrainClass(TerrainClass.PLAINS)
                .temperatureBand(ClimateBands.BAND_FROZEN)
                .build());
        descriptors.add(
            BiomeDescriptor.builder(hot, "test")
                .roles(BiomeRole.LAND)
                .terrainClass(TerrainClass.PLAINS)
                .temperatureBand(ClimateBands.BAND_HOT)
                .build());
        descriptors.add(
            BiomeDescriptor.builder(plains, "test")
                .roles(BiomeRole.LAND)
                .terrainClass(TerrainClass.PLAINS)
                .temperatureBand(ClimateBands.BAND_TEMPERATE)
                .build());
        descriptors.add(
            BiomeDescriptor.builder(mountains, "test")
                .roles(BiomeRole.LAND)
                .terrainClass(TerrainClass.MOUNTAINS)
                .temperatureBand(ClimateBands.BAND_TEMPERATE)
                .build());
        BiomeSelector selector = selector(descriptors, new AllSupportedAdapter());

        SelectionResult coldResult = selector
            .select(context("default", BiomeRole.LAND, TerrainClass.PLAINS, 100, 100, -0.9D, 0.0D, plains), null);
        assertEquals(frozen, coldResult.getBiome());
        SelectionResult hotResult = selector
            .select(context("default", BiomeRole.LAND, TerrainClass.PLAINS, 100, 100, 0.9D, 0.0D, plains), null);
        assertEquals(hot, hotResult.getBiome());
        SelectionResult plainsResult = selector
            .select(context("default", BiomeRole.LAND, TerrainClass.PLAINS, 100, 100, 0.0D, 0.0D, plains), null);
        assertEquals(plains, plainsResult.getBiome());
        assertFalse(plainsResult.isExpandedTerrainClass());
        SelectionResult mountainsResult = selector
            .select(context("default", BiomeRole.LAND, TerrainClass.MOUNTAINS, 100, 100, 0.0D, 0.0D, plains), null);
        assertEquals(mountains, mountainsResult.getBiome());
        assertFalse(mountainsResult.isExpandedTerrainClass());
    }

    @Test
    public void worldTypeRestrictionsAndPriorityTiersAreHonoured() {
        BiomeDescriptor restricted = BiomeDescriptor.builder(frozen, "test")
            .worldTypes("custom_world")
            .build();
        BiomeDescriptor apiHot = BiomeDescriptor.builder(hot, "test")
            .worldTypes("custom_world")
            .temperatureBand(ClimateBands.BAND_HOT)
            .build();
        BiomeCatalog restrictedCatalog = new BiomeCatalog(
            java.util.Arrays.asList(restricted, apiHot),
            new CatalogStats.Builder().build());
        BiomeSelector selector = new BiomeSelector(restrictedCatalog, new AllSupportedAdapter(), 1600.0D);
        assertNullResult(
            selector.select(context("default", BiomeRole.LAND, TerrainClass.PLAINS, 0, 0, -0.9D, 0.0D, plains), null),
            plains);
        SelectionResult customResult = selector
            .select(context("custom_world", BiomeRole.LAND, TerrainClass.PLAINS, 0, 0, -0.9D, 0.0D, plains), null);
        assertFalse(customResult.isVanillaFallback());
        assertTrue(customResult.getBiome() == hot || customResult.getBiome() == frozen);

        List<BiomeDescriptor> oceanDescriptors = new ArrayList<BiomeDescriptor>();
        oceanDescriptors.add(
            BiomeDescriptor.builder(oceanLow, "test")
                .roles(BiomeRole.OCEAN, BiomeRole.DEEP_OCEAN)
                .temperatureBand(ClimateBands.BAND_TEMPERATE)
                .weight(5.0D)
                .build());
        oceanDescriptors.add(
            BiomeDescriptor.builder(oceanHigh, "owner")
                .roles(BiomeRole.OCEAN, BiomeRole.DEEP_OCEAN)
                .temperatureBand(ClimateBands.BAND_TEMPERATE)
                .weight(0.1D)
                .priority(100)
                .build());
        BiomeSelector oceanSelector = selector(oceanDescriptors, new AllSupportedAdapter());
        assertEquals(
            oceanHigh,
            oceanSelector
                .select(
                    context("default", BiomeRole.OCEAN, TerrainClass.OCEAN, 512, -512, 0.0D, 0.0D, BiomeGenBase.ocean),
                    null)
                .getBiome());
    }

    @Test
    public void vanillaCatalogPreservesOceanAndDeepOceanRoles() {
        BiomeCatalog catalog = BiomeCatalogBuilder.build(temporaryFolder.getRoot(), Collections.emptyList());
        BiomeSelector selector = selector(catalog.getDescriptors(), new VanillaGeneratorAdapter());
        assertEquals(
            BiomeGenBase.frozenOcean,
            selector
                .select(
                    context("default", BiomeRole.OCEAN, TerrainClass.OCEAN, 64, 64, -0.9D, 0.0D, BiomeGenBase.ocean),
                    null)
                .getBiome());
        assertEquals(
            BiomeGenBase.ocean,
            selector
                .select(
                    context("default", BiomeRole.OCEAN, TerrainClass.OCEAN, 64, 64, 0.0D, 0.0D, BiomeGenBase.ocean),
                    null)
                .getBiome());
        assertEquals(
            BiomeGenBase.deepOcean,
            selector
                .select(
                    context(
                        "default",
                        BiomeRole.DEEP_OCEAN,
                        TerrainClass.DEEP_OCEAN,
                        64,
                        64,
                        0.0D,
                        0.0D,
                        BiomeGenBase.deepOcean),
                    null)
                .getBiome());
        assertEquals(
            BiomeGenBase.frozenOcean,
            selector
                .select(
                    context(
                        "default",
                        BiomeRole.DEEP_OCEAN,
                        TerrainClass.DEEP_OCEAN,
                        64,
                        64,
                        -0.9D,
                        0.0D,
                        BiomeGenBase.deepOcean),
                    null)
                .getBiome());
    }

    @Test
    public void rareBiomesUseSeparateCoherentPassAndAreNeverLost() {
        List<BiomeDescriptor> descriptors = new ArrayList<BiomeDescriptor>();
        descriptors.add(
            BiomeDescriptor.builder(plains, "test")
                .roles(BiomeRole.LAND)
                .temperatureBand(ClimateBands.BAND_TEMPERATE)
                .weight(1.0D)
                .build());
        descriptors.add(
            BiomeDescriptor.builder(frozen, "test")
                .roles(BiomeRole.LAND)
                .terrainClass(TerrainClass.PLAINS)
                .temperatureBand(ClimateBands.BAND_TEMPERATE)
                .weight(1.0D)
                .rare(true)
                .build());
        BiomeSelector selector = selector(descriptors, new AllSupportedAdapter());
        int rareCount = 0;
        int normalCount = 0;
        for (int i = 0; i < 400; i++) {
            int x = i * 256 - 50000;
            int z = (i % 41) * 256 - 5000;
            SelectionResult result = selector
                .select(context("default", BiomeRole.LAND, TerrainClass.PLAINS, x, z, 0.0D, 0.0D, plains), null);
            assertNotNull(result.getBiome());
            if (result.isRareSelection()) {
                rareCount++;
                assertEquals(frozen, result.getBiome());
            } else {
                normalCount++;
                assertEquals(plains, result.getBiome());
            }
            SelectionResult repeat = selector
                .select(context("default", BiomeRole.LAND, TerrainClass.PLAINS, x, z, 0.0D, 0.0D, plains), null);
            assertEquals(result.getBiome(), repeat.getBiome());
            assertEquals(result.isRareSelection(), repeat.isRareSelection());
        }
        assertTrue("Rare pass should produce occasional rare regions", rareCount > 0);
        assertTrue("Normal biomes should dominate", normalCount > rareCount);

        BiomeSelector rareOnly = selector(
            Collections.singletonList(
                BiomeDescriptor.builder(frozen, "test")
                    .roles(BiomeRole.LAND)
                    .terrainClass(TerrainClass.PLAINS)
                    .temperatureBand(ClimateBands.BAND_TEMPERATE)
                    .rare(true)
                    .build()),
            new AllSupportedAdapter());
        SelectionResult only = rareOnly
            .select(context("default", BiomeRole.LAND, TerrainClass.PLAINS, 0, 0, 0.0D, 0.0D, plains), null);
        assertFalse(only.isVanillaFallback());
        assertEquals(frozen, only.getBiome());
        assertTrue(only.isRareSelection());
    }

    @Test
    public void softExpansionAndVanillaFallbackNeverReturnNull() {
        List<BiomeDescriptor> descriptors = new ArrayList<BiomeDescriptor>();
        descriptors.add(
            BiomeDescriptor.builder(mountains, "test")
                .roles(BiomeRole.LAND)
                .terrainClass(TerrainClass.MOUNTAINS)
                .temperatureBand(ClimateBands.BAND_HOT)
                .build());
        BiomeSelector selector = selector(descriptors, new AllSupportedAdapter());
        SelectionResult expanded = selector
            .select(context("default", BiomeRole.LAND, TerrainClass.PLAINS, 10, 10, -0.9D, 0.0D, plains), null);
        assertEquals(mountains, expanded.getBiome());
        assertTrue(expanded.isExpandedTerrainClass());
        assertTrue(expanded.isRelaxedClimate());
        assertFalse(expanded.isVanillaFallback());

        SelectionResult fallback = selector.select(
            context("default", BiomeRole.OCEAN, TerrainClass.OCEAN, 10, 10, 0.0D, 0.0D, BiomeGenBase.ocean),
            null);
        assertTrue(fallback.isVanillaFallback());
        assertEquals(BiomeGenBase.ocean, fallback.getBiome());
        assertNotNull(fallback.getBiome());
        assertNull(fallback.getDescriptor());
    }

    private static void assertNullResult(SelectionResult result, BiomeGenBase expectedFallback) {
        assertTrue(result.isVanillaFallback());
        assertEquals(expectedFallback, result.getBiome());
    }
}
