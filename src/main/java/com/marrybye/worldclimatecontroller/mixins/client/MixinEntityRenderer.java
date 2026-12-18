package com.marrybye.worldclimatecontroller.mixins.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.marrybye.worldclimatecontroller.api.WorldClimate;

/**
 * Client weather renderer hook owned by WCC. Both vanilla weather temperature reads (rain splash particles and
 * rain/snow rendering) are redirected to WCC's single snow decision instead of legacy biome temperature metadata.
 */
@Mixin(EntityRenderer.class)
public class MixinEntityRenderer {

    @Redirect(
        method = "addRainParticles",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/biome/BiomeGenBase;getFloatTemperature(III)F"))
    private float wcc$weatherTemperatureInParticles(BiomeGenBase biome, int x, int y, int z) {
        return weatherTemperatureAt(x, y, z);
    }

    @Redirect(
        method = "renderRainSnow",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/biome/BiomeGenBase;getFloatTemperature(III)F"))
    private float wcc$weatherTemperatureInRender(BiomeGenBase biome, int x, int y, int z) {
        return weatherTemperatureAt(x, y, z);
    }

    /**
     * Uses the column precipitation height, not the camera-relative y passed by {@code renderRainSnow}, so flying
     * above a warm column never renders snow while the ground below has rain.
     */
    private static float weatherTemperatureAt(int x, int y, int z) {
        World world = Minecraft.getMinecraft().theWorld;
        if (world != null) {
            int surfaceY = world.getPrecipitationHeight(x, z);
            if (surfaceY > 0 && surfaceY <= 255) {
                y = surfaceY;
            }
        }
        return WorldClimate.weatherTemperatureAt(world, x, y, z);
    }
}
