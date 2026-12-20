package com.marrybye.worldclimatecontroller.common;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.util.Collections;

import net.minecraft.world.WorldType;
import net.minecraft.world.gen.layer.IntCache;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import com.marrybye.worldclimatecontroller.catalog.BiomeCatalog;
import com.marrybye.worldclimatecontroller.catalog.BiomeCatalogBuilder;
import com.marrybye.worldclimatecontroller.catalog.BiomeRegistry;
import com.marrybye.worldclimatecontroller.catalog.BiomeSelector;
import com.marrybye.worldclimatecontroller.catalog.GeneratorMode;
import com.marrybye.worldclimatecontroller.catalog.SelectionMetrics;
import com.marrybye.worldclimatecontroller.catalog.VanillaGeneratorAdapter;
import com.marrybye.worldclimatecontroller.common.audit.AuditReport;
import com.marrybye.worldclimatecontroller.common.audit.AuditRunner;
import com.marrybye.worldclimatecontroller.common.gen.LayerBuilder;
import com.marrybye.worldclimatecontroller.compat.CompatBridges;
import com.marrybye.worldclimatecontroller.core.ClimateMap;
import com.marrybye.worldclimatecontroller.core.ClimateParams;

public class LayerBuilderAndAuditTest {

    private static final long SEED = 722837525338461470L;

    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    private BiomeCatalog catalog;

    @Before
    public void setUp() {
        BiomeRegistry.clear();
        CompatBridges.clearCache();
        catalog = BiomeCatalogBuilder.build(temporaryFolder.getRoot(), Collections.emptyList());
    }

    @Test
    public void wrapStackInjectsOnlyBaseLayerAndRunsSelection() {
        ClimateMap map = new ClimateMap(SEED, 0, new ClimateParams(25));
        VanillaGeneratorAdapter adapter = new VanillaGeneratorAdapter();
        BiomeSelector selector = new BiomeSelector(catalog, adapter, 1600.0D);
        SelectionMetrics metrics = new SelectionMetrics();
        try {
            LayerBuilder.BuiltLayers raw = LayerBuilder
                .buildStack(SEED, WorldType.DEFAULT, GeneratorMode.PASSIVE, null, null);
            LayerBuilder.BuiltLayers wrapped = LayerBuilder
                .buildWrapStack(SEED, WorldType.DEFAULT, "default", map, catalog, selector, adapter, metrics);
            assertFalse(raw.isInjected());
            assertFalse(LayerBuilder.layerChainContainsWcc(raw.getGenerationLayer()));
            assertTrue(wrapped.isInjected());
            assertFalse(wrapped.isForeignDetected());
            assertTrue(LayerBuilder.layerChainContainsWcc(wrapped.getGenerationLayer()));
            assertTrue(LayerBuilder.layerChainContainsWcc(wrapped.getIndexLayer()));
            com.marrybye.worldclimatecontroller.common.gen.WccBaseLayer baseLayer = LayerBuilder
                .findWccBaseLayer(wrapped.getGenerationLayer());
            assertNotNull(baseLayer);
            assertEquals(64, baseLayer.getCellSizeBlocks());

            LayerBuilder.BuiltLayers large = LayerBuilder
                .buildWrapStack(SEED, WorldType.LARGE_BIOMES, "largeBiomes", map, catalog, selector, adapter, metrics);
            assertTrue(large.isInjected());
            com.marrybye.worldclimatecontroller.common.gen.WccBaseLayer largeBaseLayer = LayerBuilder
                .findWccBaseLayer(large.getGenerationLayer());
            assertNotNull(largeBaseLayer);
            assertEquals(256, largeBaseLayer.getCellSizeBlocks());

            IntCache.resetIntCache();
            int[] rawIds = raw.getGenerationLayer()
                .getInts(-32, -32, 64, 64)
                .clone();
            IntCache.resetIntCache();
            int[] wrappedIds = wrapped.getGenerationLayer()
                .getInts(-32, -32, 64, 64)
                .clone();
            IntCache.resetIntCache();
            assertEquals(rawIds.length, wrappedIds.length);
            boolean differs = false;
            for (int i = 0; i < rawIds.length; i++) {
                if (rawIds[i] != wrappedIds[i]) {
                    differs = true;
                    break;
                }
            }
            assertTrue("WCC base layer should replace some vanilla base decisions", differs);
            assertTrue("Selection metrics should record selections", metrics.getSelected() > 0);
            assertTrue(
                "Rare pass metrics should exist",
                metrics.getSelectedByRole()
                    .containsKey("LAND"));
        } finally {
            map.close();
        }
    }

    @Test
    public void auditReportsRoleSafetyAndCatalogNumbersForWrapAndPassive() {
        AuditReport wrap = AuditRunner
            .run(SEED, WorldType.DEFAULT, "default", GeneratorMode.WRAP, new ClimateParams(25), 1600, catalog, 20);
        assertTrue(wrap.wrapMode);
        assertTrue(wrap.layerInjected);
        assertEquals("WRAP", wrap.mode);
        assertEquals(20, wrap.areaChunks);
        assertEquals(6400, wrap.columns);
        assertEquals(0, wrap.oceanOnLand);
        assertEquals(0, wrap.landInWater);
        assertTrue(wrap.catalogAccepted > 40);
        assertTrue(wrap.missingDescriptors.isEmpty());
        assertTrue(wrap.selected > 0);
        assertTrue(wrap.borderClassChanges >= 0);
        assertTrue(wrap.heightJumpEdges >= 0);
        assertTrue(wrap.rawHeightJumpEdges >= 0);
        assertTrue(
            wrap.formatLines()
                .size() >= 7);
        // Deterministic: second run produces identical numbers.
        AuditReport repeat = AuditRunner
            .run(SEED, WorldType.DEFAULT, "default", GeneratorMode.WRAP, new ClimateParams(25), 1600, catalog, 20);
        assertEquals(wrap.selected, repeat.selected);
        assertEquals(wrap.oceanOnLand, repeat.oceanOnLand);
        assertEquals(wrap.classMismatchColumns, repeat.classMismatchColumns);
        assertEquals(wrap.borderClassChanges, repeat.borderClassChanges);
        assertEquals(wrap.heightJumpEdges, repeat.heightJumpEdges);

        AuditReport passive = AuditRunner
            .run(SEED, WorldType.DEFAULT, "default", GeneratorMode.PASSIVE, new ClimateParams(25), 1600, catalog, 20);
        assertFalse(passive.wrapMode);
        assertFalse(passive.layerInjected);
        assertEquals("PASSIVE", passive.mode);
        assertEquals(0, passive.oceanOnLand);
        assertEquals(0, passive.landInWater);
        assertEquals(0, passive.selected);
    }

    @Test
    public void previewSourceUsesRealLayersInWrapAndPassive() {
        com.marrybye.worldclimatecontroller.common.world.WorldSyncInfo wrapInfo = new com.marrybye.worldclimatecontroller.common.world.WorldSyncInfo(
            SEED,
            "default",
            GeneratorMode.WRAP,
            ClimateParams.CURRENT_ALGORITHM_VERSION,
            25,
            1600,
            catalog.getHash(),
            "test",
            false);
        com.marrybye.worldclimatecontroller.common.preview.WccPreviewSource wrapSource = new com.marrybye.worldclimatecontroller.common.preview.WccPreviewSource(
            wrapInfo,
            catalog);
        try {
            assertTrue(wrapSource.isWrapActive());
            int nonNull = 0;
            for (int z = -256; z <= 256; z += 64) {
                for (int x = -256; x <= 256; x += 64) {
                    com.marrybye.worldclimatecontroller.api.PreviewColumn column = wrapSource.sampleColumn(x, z);
                    assertNotNull(column);
                    assertNotNull(column.getBiome());
                    assertTrue(column.getHeight() >= 1.0F && column.getHeight() <= 250.0F);
                    com.marrybye.worldclimatecontroller.api.PreviewColumn again = wrapSource.sampleColumn(x, z);
                    assertEquals(column.getBiome(), again.getBiome());
                    assertEquals(column.getHeight(), again.getHeight(), 0.0F);
                    assertEquals(column.getRegionKind(), again.getRegionKind());
                    nonNull++;
                }
            }
            assertTrue(nonNull > 0);
        } finally {
            wrapSource.close();
        }

        com.marrybye.worldclimatecontroller.common.world.WorldSyncInfo passiveInfo = new com.marrybye.worldclimatecontroller.common.world.WorldSyncInfo(
            SEED,
            "default",
            GeneratorMode.PASSIVE,
            ClimateParams.CURRENT_ALGORITHM_VERSION,
            25,
            1600,
            catalog.getHash(),
            "test",
            false);
        com.marrybye.worldclimatecontroller.common.preview.WccPreviewSource passiveSource = new com.marrybye.worldclimatecontroller.common.preview.WccPreviewSource(
            passiveInfo,
            catalog);
        try {
            assertFalse(passiveSource.isWrapActive());
            assertNotNull(
                passiveSource.sampleColumn(100, -100)
                    .getBiome());
        } finally {
            passiveSource.close();
        }
    }
}
