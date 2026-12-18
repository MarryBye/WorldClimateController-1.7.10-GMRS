package com.marrybye.worldclimatecontroller.mixins;

import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.marrybye.worldclimatecontroller.api.WorldClimate;

/** Routes vanilla world snow and water-freeze checks through WCC's authoritative temperature. */
@Mixin(World.class)
public class MixinWorld {

    @Redirect(
        method = "canSnowAtBody",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/biome/BiomeGenBase;getFloatTemperature(III)F"))
    private float wcc$snowTemperature(BiomeGenBase biome, int x, int y, int z) {
        World world = (World) (Object) this;
        return WorldClimate.isSnowyAt(world, x, y, z) ? -1.0F : 1.0F;
    }

    @Redirect(
        method = "canBlockFreezeBody",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/biome/BiomeGenBase;getFloatTemperature(III)F"))
    private float wcc$freezeTemperature(BiomeGenBase biome, int x, int y, int z) {
        World world = (World) (Object) this;
        return WorldClimate.isFreezingAt(world, x, y, z) ? -1.0F : 1.0F;
    }
}
