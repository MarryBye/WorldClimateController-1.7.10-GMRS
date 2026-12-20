package com.marrybye.worldclimatecontroller.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PlacementFieldTest {

    @Test
    public void deterministicInRangeAndSaltDependent() {
        double first = PlacementField.sample(722837525338461470L, 42L, 1.25D, -0.75D);
        assertEquals(0.5611392144310793D, first, 0.0D);
        assertEquals(first, PlacementField.sample(722837525338461470L, 42L, 1.25D, -0.75D), 0.0D);
        assertNotEquals(first, PlacementField.sample(722837525338461470L, 43L, 1.25D, -0.75D), 0.0D);
        assertNotEquals(first, PlacementField.sample(1L, 42L, 1.25D, -0.75D), 0.0D);
        for (int x = -100; x <= 100; x += 7) {
            for (int z = -100; z <= 100; z += 9) {
                double value = PlacementField.sample(99L, 7L, x / 13.0D, z / 11.0D);
                assertTrue(value >= 0.0D && value <= 1.0D);
            }
        }
    }

    @Test
    public void fieldIsCoherentAcrossSmallSteps() {
        double previous = PlacementField.sample(123L, 456L, 0.0D, 0.0D);
        for (int i = 1; i <= 200; i++) {
            double current = PlacementField.sample(123L, 456L, i * 0.02D, 0.0D);
            assertTrue("Field should change smoothly over small distances", Math.abs(current - previous) < 0.15D);
            previous = current;
        }
    }

    @Test
    public void vanillaTemperatureMappingMatchesSnowThreshold() {
        assertEquals(ClimateBands.SNOW_TEMPERATURE_MAX, ClimateRules.vanillaBiomeTemperatureToWcc(0.15D), 1.0E-9D);
        assertEquals(1.0D, ClimateRules.vanillaBiomeTemperatureToWcc(2.0D), 1.0E-9D);
        assertTrue(ClimateRules.vanillaBiomeTemperatureToWcc(2.0D) > 0.8D);
        assertTrue(ClimateRules.vanillaBiomeTemperatureToWcc(0.0D) <= ClimateBands.SNOW_TEMPERATURE_MAX);
        assertEquals(-1.0D, ClimateRules.vanillaRainfallToHumidity(0.0D), 0.0D);
        assertEquals(1.0D, ClimateRules.vanillaRainfallToHumidity(1.0D), 0.0D);
    }
}
