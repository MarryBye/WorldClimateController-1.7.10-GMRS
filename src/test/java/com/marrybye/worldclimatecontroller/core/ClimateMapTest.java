package com.marrybye.worldclimatecontroller.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.Test;

public class ClimateMapTest {

    private static final long SEED = 722837525338461470L;

    @Test
    public void deterministicWithFixedReferenceNumbers() {
        ClimateMap map = new ClimateMap(SEED, 0, new ClimateParams(25));
        double[] out = new double[2];
        assertSample(map, 0, 0, 0.14461513499971726D, 0.7709252560546709D, out);
        assertSample(map, 1000, -1000, 0.6482791216121996D, 0.7578407159503677D, out);
        assertSample(map, -250000, 123456, -0.9825145560391246D, 0.7507756721036433D, out);
        assertSample(map, 6400, 3200, -0.5123984927062212D, 0.2372404568491472D, out);
        assertSample(map, -76, 256, 0.15305449651410458D, 0.7448307048002201D, out);

        // Repeated evaluation after cache eviction/clear must reproduce bit-identical values.
        map.clearCache();
        assertSample(map, 1000, -1000, 0.6482791216121996D, 0.7578407159503677D, out);
        ClimateMap fresh = new ClimateMap(SEED, 0, new ClimateParams(25));
        assertSample(fresh, -250000, 123456, -0.9825145560391246D, 0.7507756721036433D, out);
    }

    @Test
    public void dimensionIsPartOfClimateKey() {
        ClimateMap overworld = new ClimateMap(SEED, 0, new ClimateParams(25));
        ClimateMap nether = new ClimateMap(SEED, -1, new ClimateParams(25));
        double[] a = new double[2];
        double[] b = new double[2];
        overworld.sampleClimate(1000, -1000, a);
        nether.sampleClimate(1000, -1000, b);
        assertNotEquals(a[0], b[0], 0.0D);
        assertNotEquals(a[1], b[1], 0.0D);
        assertEquals(-0.07003480702805111D, b[0], 0.0D);
        assertEquals(-0.7519891664586837D, b[1], 0.0D);
    }

    @Test
    public void valuesStayInRangeAndBandsExistBroadly() {
        ClimateMap map = new ClimateMap(SEED, 0, new ClimateParams(25));
        double[] out = new double[2];
        int[] tempBands = new int[ClimateBands.BAND_COUNT];
        int[] humBands = new int[ClimateBands.BAND_COUNT];
        int samples = 0;
        for (int z = -8192; z <= 8192; z += 128) {
            for (int x = -8192; x <= 8192; x += 128) {
                map.sampleClimate(x, z, out);
                assertTrue(out[0] >= -1.0D && out[0] <= 1.0D);
                assertTrue(out[1] >= -1.0D && out[1] <= 1.0D);
                tempBands[ClimateBands.temperatureBand(out[0])]++;
                humBands[ClimateBands.humidityBand(out[1])]++;
                samples++;
            }
        }
        assertTrue("All temperature bands should exist", samples > 10000);
        for (int i = 0; i < ClimateBands.BAND_COUNT; i++) {
            assertTrue("Temperature band " + i + " should cover a broad share", tempBands[i] > samples * 0.05);
            assertTrue("Humidity band " + i + " should exist", humBands[i] > samples * 0.01);
        }
    }

    @Test
    public void variationSettingScalesRegionFrequencyStatistically() {
        ClimateMap calm = new ClimateMap(SEED, 0, new ClimateParams(0));
        ClimateMap frequent = new ClimateMap(SEED, 0, new ClimateParams(100));
        double calmDelta = meanAbsDelta(calm);
        double frequentDelta = meanAbsDelta(frequent);
        assertTrue(
            "Variation=100 must produce more frequent climate change than variation=0",
            frequentDelta > calmDelta * 1.5D);
        assertNotEquals(0.0D, calmDelta, 0.0D);
        // Reference determinism of the parameter effect.
        assertEquals(calmDelta, meanAbsDelta(new ClimateMap(SEED, 0, new ClimateParams(0))), 0.0D);
        assertEquals(frequentDelta, meanAbsDelta(new ClimateMap(SEED, 0, new ClimateParams(100))), 0.0D);
    }

    private static double meanAbsDelta(ClimateMap map) {
        double[] a = new double[2];
        double[] b = new double[2];
        double sum = 0.0D;
        int count = 0;
        for (int z = -8192; z <= 8192; z += 256) {
            for (int x = -8192; x < 8192; x += 256) {
                map.sampleClimate(x, z, a);
                map.sampleClimate(x + 256, z, b);
                sum += Math.abs(a[0] - b[0]);
                count++;
            }
        }
        return sum / count;
    }

    @Test
    public void largeAreaHasNoForbiddenBandNeighbours() {
        ClimateMap map = new ClimateMap(SEED, 0, new ClimateParams(25));
        int step = 64;
        int width = 10000 / step;
        int[] bands = new int[width * width];
        for (int z = 0; z < width; z++) {
            for (int x = 0; x < width; x++) {
                bands[x + z * width] = ClimateBands
                    .temperatureBand(map.getTemperature(-5000 + x * step, -5000 + z * step));
            }
        }
        for (int z = 0; z < width; z++) {
            for (int x = 0; x < width; x++) {
                int band = bands[x + z * width];
                if (x + 1 < width) {
                    int other = bands[x + 1 + z * width];
                    assertTrue(
                        "Forbidden transition " + band + " -> " + other,
                        ClimateRules.canTemperatureBandsNeighbour(band, other));
                }
                if (z + 1 < width) {
                    int other = bands[x + (z + 1) * width];
                    assertTrue(
                        "Forbidden transition " + band + " -> " + other,
                        ClimateRules.canTemperatureBandsNeighbour(band, other));
                }
            }
        }
        assertFalse(ClimateRules.isForbiddenTemperatureTransition(ClimateBands.BAND_COLD, ClimateBands.BAND_TEMPERATE));
        assertTrue(ClimateRules.isForbiddenTemperatureTransition(ClimateBands.BAND_FROZEN, ClimateBands.BAND_HOT));
    }

    @Test
    public void cacheIsDeterministicAndBounded() {
        ClimateMap map = new ClimateMap(SEED, 0, new ClimateParams(25));
        double[] first = new double[2];
        double[] second = new double[2];
        // Force many tiles spread across the world so the cache reaches its limit.
        for (int i = 0; i < 400; i++) {
            int x = i * 4096 - 800000;
            int z = (i % 17) * 4096 - 30000;
            map.sampleClimate(x, z, first);
            map.sampleClimate(x, z, second);
            assertEquals(first[0], second[0], 0.0D);
            assertEquals(first[1], second[1], 0.0D);
            assertTrue("Cache size must stay bounded", map.getCacheSize() <= ClimateMap.MAX_CACHE_TILES);
        }
        assertTrue(map.getCacheSize() > 0);
        map.clearCache();
        assertEquals(0, map.getCacheSize());
        map.sampleClimate(1000, -1000, first);
        assertEquals(0.6482791216121996D, first[0], 0.0D);
        assertEquals(0.7578407159503677D, first[1], 0.0D);
    }

    @Test
    public void altitudeCoolingAppliesAboveStartHeight() {
        ClimateMap map = new ClimateMap(SEED, 0, new ClimateParams(25));
        double at63 = map.getTemperatureAtHeight(1024, 63, -2048);
        double at80 = map.getTemperatureAtHeight(1024, 80, -2048);
        double at150 = map.getTemperatureAtHeight(1024, 150, -2048);
        assertEquals(map.getTemperature(1024, -2048), at63, 0.0D);
        assertEquals(at63, at80, 0.0D);
        assertTrue(at150 < at80);
        assertEquals(at80 - (70 * 0.05D / 40.0D), at150, 1.0E-12D);
    }

    @Test
    public void cacheIsSafeForConcurrentSampling() throws Exception {
        final ClimateMap map = new ClimateMap(SEED, 0, new ClimateParams(25));
        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            Future<double[]>[] futures = new Future[4];
            for (int t = 0; t < futures.length; t++) {
                final int offset = t * 777;
                futures[t] = pool.submit(new Callable<double[]>() {

                    @Override
                    public double[] call() {
                        double[] out = new double[2];
                        double sum = 0.0D;
                        for (int i = 0; i < 500; i++) {
                            map.sampleClimate(1000 + offset + i * 17, -1000 - i * 13, out);
                            sum += out[0] + out[1];
                        }
                        return new double[] { sum, map.getCacheSize() };
                    }
                });
            }
            for (Future<double[]> future : futures) {
                double[] result = future.get();
                assertTrue(result[1] <= ClimateMap.MAX_CACHE_TILES);
            }
            double[] out = new double[2];
            map.sampleClimate(1000, -1000, out);
            assertEquals(0.6482791216121996D, out[0], 0.0D);
            assertEquals(0.7578407159503677D, out[1], 0.0D);
        } finally {
            pool.shutdownNow();
        }
    }

    private static void assertSample(ClimateMap map, int x, int z, double expectedTemp, double expectedHum,
        double[] out) {
        map.sampleClimate(x, z, out);
        assertEquals(expectedTemp, out[0], 0.0D);
        assertEquals(expectedHum, out[1], 0.0D);
        assertEquals(expectedTemp, map.getTemperature(x, z), 0.0D);
        assertEquals(expectedHum, map.getHumidity(x, z), 0.0D);
        ClimateSample sample = map.sample(x, z);
        assertEquals(expectedTemp, sample.getTemperature(), 0.0D);
        assertEquals(expectedHum, sample.getHumidity(), 0.0D);
    }
}
