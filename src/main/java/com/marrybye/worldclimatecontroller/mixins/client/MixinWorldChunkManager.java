package com.marrybye.worldclimatecontroller.mixins.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.World;
import net.minecraft.world.biome.WorldChunkManager;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.marrybye.worldclimatecontroller.api.WorldClimate;

/** Single client weather temperature hook owned by WCC. */
@Mixin(WorldChunkManager.class)
public class MixinWorldChunkManager {

    @Inject(method = "getTemperatureAtHeight", at = @At("HEAD"), cancellable = true)
    private void wcc$getTemperatureAtHeight(float temperature, int height, CallbackInfoReturnable<Float> cir) {
        Minecraft mc = Minecraft.getMinecraft();
        World world = mc == null ? null : mc.theWorld;
        if (!WorldClimate.isOverworldClimate(world)) {
            return;
        }
        cir.setReturnValue(WorldClimate.clientTemperatureAtHeight(temperature, height));
    }
}
