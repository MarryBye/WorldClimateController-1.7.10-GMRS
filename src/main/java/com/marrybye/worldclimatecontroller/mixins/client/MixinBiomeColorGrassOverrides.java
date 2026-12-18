package com.marrybye.worldclimatecontroller.mixins.client;

import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.biome.BiomeGenForest;
import net.minecraft.world.biome.BiomeGenMesa;
import net.minecraft.world.biome.BiomeGenMutated;
import net.minecraft.world.biome.BiomeGenSwamp;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.marrybye.worldclimatecontroller.client.BiomeColorService;

/**
 * Vanilla biomes that override the grass color getter without calling the base method (dark forest, mesa, swamp,
 * mutated). They still honor explicit declarative WCC colors; undeclared channels keep their vanilla special colors.
 */
@Mixin(
    value = { BiomeGenForest.class, BiomeGenMesa.class, BiomeGenMutated.class, BiomeGenSwamp.class },
    priority = 1100)
public class MixinBiomeColorGrassOverrides {

    @Inject(method = "getBiomeGrassColor", at = @At("RETURN"), cancellable = true)
    private void wcc$grassColor(int x, int y, int z, CallbackInfoReturnable<Integer> cir) {
        int color = BiomeColorService.descriptorColor(BiomeColorService.TYPE_GRASS, (BiomeGenBase) (Object) this);
        if (color >= 0) {
            cir.setReturnValue(color);
        }
    }
}
