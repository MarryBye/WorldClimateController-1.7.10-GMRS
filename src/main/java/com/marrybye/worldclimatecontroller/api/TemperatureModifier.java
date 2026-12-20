package com.marrybye.worldclimatecontroller.api;

import net.minecraft.world.World;

/**
 * Optional soft hook for mods that want to adjust WCC's authoritative temperature without hard dependencies. Called
 * on the WCC temperature scale [-1, 1] for overworld queries; modifiers must be deterministic and thread-safe.
 */
public interface TemperatureModifier {

    float modifyTemperature(World world, int blockX, int blockY, int blockZ, float temperature);
}
