package com.marrybye.worldclimatecontroller.client;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.world.biome.BiomeGenBase;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import com.marrybye.mbui.ui.UiChunkMap;
import com.marrybye.worldclimatecontroller.api.PreviewColumn;
import com.marrybye.worldclimatecontroller.catalog.BiomeCatalog;
import com.marrybye.worldclimatecontroller.catalog.BiomeCatalogBuilder;
import com.marrybye.worldclimatecontroller.catalog.GeneratorMode;
import com.marrybye.worldclimatecontroller.common.preview.WccPreviewSource;
import com.marrybye.worldclimatecontroller.common.world.WorldSyncInfo;
import com.marrybye.worldclimatecontroller.compat.CompatBridges;
import com.marrybye.worldclimatecontroller.core.ClimateBands;
import com.marrybye.worldclimatecontroller.core.ClimateMap;
import com.marrybye.worldclimatecontroller.core.ClimateParams;

/** Headless checks for the preview color ramp, winter biome visibility and raster sampling cost. */
public class PreviewQualityTest {

    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Before
    public void setUp() {
        com.marrybye.worldclimatecontroller.catalog.BiomeRegistry.clear();
        com.marrybye.worldclimatecontroller.api.BiomeRegistry.clear();
        CompatBridges.clearCache();
    }

    @After
    public void tearDown() {
        com.marrybye.worldclimatecontroller.catalog.BiomeRegistry.clear();
        com.marrybye.worldclimatecontroller.api.BiomeRegistry.clear();
    }

    @Test
    public void temperaturePaletteIsContinuousWideAndDistinctAcrossFullRange() {
        Set<Integer> colors = new HashSet<Integer>();
        int previous = PreviewPalette
            .colorForSample(null, -1.0F, 64.0F, PreviewColumn.KIND_LAND, 63, PreviewMode.TEMPERATURE, 1.0F);
        for (int step = 1; step <= 200; step++) {
            float temperature = -1.0F + step * 0.01F;
            int color = PreviewPalette
                .colorForSample(null, temperature, 64.0F, PreviewColumn.KIND_LAND, 63, PreviewMode.TEMPERATURE, 1.0F);
            colors.add(Integer.valueOf(color));
            int delta = Math.max(
                Math.abs(((color >> 16) & 255) - ((previous >> 16) & 255)),
                Math.max(
                    Math.abs(((color >> 8) & 255) - ((previous >> 8) & 255)),
                    Math.abs((color & 255) - (previous & 255))));
            assertTrue(
                "Temperature color ramp has a abrupt jump at step " + step + " (delta=" + delta + ")",
                delta <= 24);
            previous = color;
        }
        assertTrue("Expected a wide continuous palette, got " + colors.size() + " colors", colors.size() >= 120);

        int frozen = PreviewPalette
            .colorForSample(null, -0.9F, 64.0F, PreviewColumn.KIND_LAND, 63, PreviewMode.TEMPERATURE, 1.0F);
        int hot = PreviewPalette
            .colorForSample(null, 0.9F, 64.0F, PreviewColumn.KIND_LAND, 63, PreviewMode.TEMPERATURE, 1.0F);
        int distance = Math.abs(((frozen >> 16) & 255) - ((hot >> 16) & 255))
            + Math.abs(((frozen >> 8) & 255) - ((hot >> 8) & 255))
            + Math.abs((frozen & 255) - (hot & 255));
        assertTrue("Frozen and hot colors should be clearly distinct (distance=" + distance + ")", distance > 200);
    }

    @Test
    public void wrapPreviewSourceShowsWinterAndHotBiomesAcrossClimateBelts() throws Exception {
        long seed = 12345L;
        BiomeCatalog catalog = BiomeCatalogBuilder.build(temporaryFolder.getRoot(), java.util.Collections.emptyList());
        WorldSyncInfo info = new WorldSyncInfo(
            seed,
            "default",
            GeneratorMode.WRAP,
            ClimateParams.CURRENT_ALGORITHM_VERSION,
            25,
            1600,
            catalog.getHash(),
            "preview-test",
            false);
        ClimateMap map = new ClimateMap(seed, 0, new ClimateParams(ClimateParams.CURRENT_ALGORITHM_VERSION, 25));
        WccPreviewSource source = new WccPreviewSource(info, catalog);
        try {
            int frozenColumns = 0;
            int hotColumns = 0;
            int frozenBiomes = 0;
            int hotBiomes = 0;
            Set<BiomeGenBase> seen = new HashSet<BiomeGenBase>();
            for (int z = -4096; z <= 4096; z += 256) {
                for (int x = -4096; x <= 4096; x += 256) {
                    PreviewColumn column = source.sampleColumn(x, z);
                    assertNotNull(column);
                    assertNotNull(column.getBiome());
                    seen.add(column.getBiome());
                    int band = ClimateBands.temperatureBand(map.getTemperature(x, z));
                    if (band == ClimateBands.BAND_FROZEN) {
                        frozenColumns++;
                        if (column.getBiome()
                            .getEnableSnow() || column.getBiome() == BiomeGenBase.frozenOcean
                            || column.getBiome() == BiomeGenBase.frozenRiver
                            || column.getBiome() == BiomeGenBase.coldBeach) {
                            frozenBiomes++;
                        }
                    } else if (band == ClimateBands.BAND_HOT) {
                        hotColumns++;
                        hotBiomes++;
                    }
                }
            }
            assertTrue("Expected frozen climate columns in wide scan", frozenColumns > 0);
            assertTrue("Expected hot climate columns in wide scan", hotColumns > 0);
            assertTrue("Expected visible frozen/winter biomes in preview", frozenBiomes > 0);
            assertTrue("Expected visible warm/hot biomes in preview", hotBiomes > 0);
            assertTrue("Expected multiple biome types in preview, got " + seen.size(), seen.size() >= 4);
        } finally {
            source.close();
            map.close();
        }
    }

    @Test
    public void previewEngineBuildsWorldRasterWithoutSevereLag() throws Exception {
        long seed = 12345L;
        BiomeCatalog catalog = BiomeCatalogBuilder.build(temporaryFolder.getRoot(), java.util.Collections.emptyList());
        WorldSyncInfo info = new WorldSyncInfo(
            seed,
            "default",
            GeneratorMode.WRAP,
            ClimateParams.CURRENT_ALGORITHM_VERSION,
            25,
            1600,
            catalog.getHash(),
            "preview-test",
            false);
        WccPreviewSource source = new WccPreviewSource(info, catalog);
        PreviewEngine engine = new PreviewEngine(info, source, 8);
        try {
            long started = System.nanoTime();
            // Sparse world-map style raster over a wide area (8192x8192 blocks) exercises the adaptive tile path.
            engine.requestRaster(
                new PreviewEngine.RasterSpec(0L, PreviewMode.BIOME, 128, 128, -256.0D, -256.0D, 256.0D, 256.0D));
            UiChunkMap.RasterLayer layer = null;
            long deadline = System.currentTimeMillis() + 10000L;
            while (System.currentTimeMillis() < deadline) {
                layer = engine.getReadyRaster();
                if (layer != null) {
                    break;
                }
                Thread.sleep(10L);
            }
            long elapsedMs = (System.nanoTime() - started) / 1000000L;
            System.out.println("WCC preview sparse world raster 128x128 over 8192x8192 blocks: " + elapsedMs + " ms");
            assertNotNull("Sparse world raster should become ready within 10s", layer);
            assertTrue(
                "Sparse world raster generation should not take >= 10s (took " + elapsedMs + " ms)",
                elapsedMs < 10000L);
            int[] colors = layer.getPixels();
            assertNotNull(colors);
            assertTrue(colors.length >= 128 * 128);
            Set<Integer> distinct = new HashSet<Integer>();
            int nonPlaceholder = 0;
            for (int color : colors) {
                if (color != PreviewPalette.placeholderColor() && (color >>> 24) != 0) {
                    nonPlaceholder++;
                    distinct.add(Integer.valueOf(color));
                }
            }
            assertTrue("Raster should contain sampled pixels", nonPlaceholder > colors.length / 2);
            assertTrue("Raster should contain multiple biome colors, got " + distinct.size(), distinct.size() >= 8);

            long denseStart = System.nanoTime();
            // Dense 65536 texel raster over 512x512 blocks exercises the tile-cache path.
            engine.requestRaster(
                new PreviewEngine.RasterSpec(1L, PreviewMode.TEMPERATURE, 256, 256, -16.0D, -16.0D, 16.0D, 16.0D));
            UiChunkMap.RasterLayer dense = null;
            long denseDeadline = System.currentTimeMillis() + 10000L;
            while (System.currentTimeMillis() < denseDeadline) {
                dense = engine.getReadyRaster();
                if (dense != null && dense.getWidth() == 256 && dense.getHeight() == 256) {
                    break;
                }
                Thread.sleep(10L);
            }
            long denseElapsedMs = (System.nanoTime() - denseStart) / 1000000L;
            System.out
                .println("WCC preview dense temperature raster 256x256 over 512x512 blocks: " + denseElapsedMs + " ms");
            assertNotNull("Dense temperature raster should become ready within 10s", dense);
            assertTrue(
                "Dense raster generation should not take >= 10s (took " + denseElapsedMs + " ms)",
                denseElapsedMs < 10000L);

            long worldStart = System.nanoTime();
            engine.requestRaster(
                new PreviewEngine.RasterSpec(2L, PreviewMode.RELIEF, 256, 160, -128.0D, -100.0D, 128.0D, 100.0D));
            UiChunkMap.RasterLayer world = null;
            long worldDeadline = System.currentTimeMillis() + 10000L;
            while (System.currentTimeMillis() < worldDeadline) {
                world = engine.getReadyRaster();
                if (world != null && world.getWidth() == 256 && world.getHeight() == 160) {
                    break;
                }
                Thread.sleep(10L);
            }
            long worldElapsedMs = (System.nanoTime() - worldStart) / 1000000L;
            System.out.println(
                "WCC preview default-zoom world relief raster 256x160 over 4096x3200 blocks: " + worldElapsedMs
                    + " ms");
            assertNotNull("Default-zoom world raster should become ready within 10s", world);
            assertTrue(
                "Default-zoom world raster should not take >= 10s (took " + worldElapsedMs + " ms)",
                worldElapsedMs < 10000L);
        } finally {
            engine.close();
        }
    }
}
