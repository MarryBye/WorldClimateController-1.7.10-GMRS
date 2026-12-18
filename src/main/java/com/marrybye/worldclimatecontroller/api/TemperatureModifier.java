package com.marrybye.worldclimatecontroller.api;

import net.minecraft.world.World;

/**
 * Optional world-level temperature hook. Snowfall uses this to turn absolute winter into a seasonal modifier instead
 * of maintaining a parallel temperature formula.
 */
public interface TemperatureModifier {

    float modifyTemperature(World world, int blockX, int blockY, int blockZ, float baseTemperature);
}
