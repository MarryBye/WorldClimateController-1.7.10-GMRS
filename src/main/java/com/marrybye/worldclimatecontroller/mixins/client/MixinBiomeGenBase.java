package com.marrybye.worldclimatecontroller.mixins.client;

import net.minecraft.world.biome.BiomeGenBase;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.marrybye.worldclimatecontroller.client.BiomeColorService;

/**
 * Applies explicit declarative WCC colors to biome color queries. Renderers and smooth-color caches that resolve colors
 * through {@link BiomeGenBase} (vanilla, Angelica/Celeritas and modded renderers) therefore see descriptor overrides
 * without extra per-mod hooks. Undeclared channels keep the biome's native color.
 */
@Mixin(value = BiomeGenBase.class, priority = 1100)
public class MixinBiomeGenBase {

    @Inject(method = "getBiomeGrassColor", at = @At("RETURN"), cancellable = true)
    private void wcc$grassColor(int x, int y, int z, CallbackInfoReturnable<Integer> cir) {
        int color = BiomeColorService.descriptorColor(BiomeColorService.TYPE_GRASS, (BiomeGenBase) (Object) this);
        if (color >= 0) {
            cir.setReturnValue(color);
        }
    }

    @Inject(method = "getBiomeFoliageColor", at = @At("RETURN"), cancellable = true)
    private void wcc$foliageColor(int x, int y, int z, CallbackInfoReturnable<Integer> cir) {
        int color = BiomeColorService.descriptorColor(BiomeColorService.TYPE_FOLIAGE, (BiomeGenBase) (Object) this);
        if (color >= 0) {
            cir.setReturnValue(color);
        }
    }

    @Inject(method = "getWaterColorMultiplier", at = @At("RETURN"), cancellable = true, remap = false)
    private void wcc$waterColor(CallbackInfoReturnable<Integer> cir) {
        int color = BiomeColorService.descriptorColor(BiomeColorService.TYPE_WATER, (BiomeGenBase) (Object) this);
        if (color >= 0) {
            cir.setReturnValue(color);
        }
    }
}
