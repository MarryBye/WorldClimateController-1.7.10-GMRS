package com.marrybye.worldclimatecontroller.mixins.client;

import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.biome.BiomeGenMesa;
import net.minecraft.world.biome.BiomeGenMutated;
import net.minecraft.world.biome.BiomeGenSwamp;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.marrybye.worldclimatecontroller.client.BiomeColorService;

/**
 * Vanilla biomes that override the foliage color getter without calling the base method (mesa, swamp, mutated). They
 * still honor explicit declarative WCC colors; undeclared channels keep their vanilla special colors.
 */
@Mixin(value = { BiomeGenMesa.class, BiomeGenMutated.class, BiomeGenSwamp.class }, priority = 1100)
public class MixinBiomeColorFoliageOverrides {

    @Inject(method = "getBiomeFoliageColor", at = @At("RETURN"), cancellable = true)
    private void wcc$foliageColor(int x, int y, int z, CallbackInfoReturnable<Integer> cir) {
        int color = BiomeColorService.descriptorColor(BiomeColorService.TYPE_FOLIAGE, (BiomeGenBase) (Object) this);
        if (color >= 0) {
            cir.setReturnValue(color);
        }
    }
}
