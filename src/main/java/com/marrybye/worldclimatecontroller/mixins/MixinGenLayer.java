package com.marrybye.worldclimatecontroller.mixins;

import net.minecraft.world.WorldType;
import net.minecraft.world.gen.layer.GenLayer;
import net.minecraft.world.gen.layer.GenLayerVoronoiZoom;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.marrybye.worldclimatecontroller.WorldClimateController;
import com.marrybye.worldclimatecontroller.common.WccGenLayer;

/** Applies WCC climate-driven biome placement to default, large-biomes and amplified overworlds. */
@Mixin(GenLayer.class)
public class MixinGenLayer {

    @Inject(method = "initializeAllBiomeGenerators", require = 0, at = @At("RETURN"))
    private static void wcc$replaceBiomes(long seed, WorldType type, CallbackInfoReturnable<GenLayer[]> callback) {
        if (!WorldClimateController.isInitialized()) {
            return;
        }
        if (type != null && type != WorldType.DEFAULT
            && type != WorldType.LARGE_BIOMES
            && type != WorldType.AMPLIFIED) {
            return;
        }
        GenLayer[] layers = callback.getReturnValue();
        if (layers == null || layers.length < 3) {
            return;
        }
        WccGenLayer climateLayer = new WccGenLayer(seed, layers[0]);
        climateLayer.initWorldGenSeed(seed);
        GenLayerVoronoiZoom voronoi = new GenLayerVoronoiZoom(10L, climateLayer);
        voronoi.initWorldGenSeed(seed);
        layers[0] = climateLayer;
        layers[1] = voronoi;
        layers[2] = climateLayer;
    }
}
