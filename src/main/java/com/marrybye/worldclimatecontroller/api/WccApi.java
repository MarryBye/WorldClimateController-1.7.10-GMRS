package com.marrybye.worldclimatecontroller.api;

import com.marrybye.worldclimatecontroller.catalog.BiomeDescriptor;
import com.marrybye.worldclimatecontroller.catalog.BiomeRegistry;
import com.marrybye.worldclimatecontroller.catalog.GeneratorAdapter;
import com.marrybye.worldclimatecontroller.catalog.GeneratorAdapters;

/**
 * Optional public API for mods that know about WCC. It is safe to guard calls with
 * {@code Loader.isModLoaded("worldclimatecontroller")}; mods that do not know about WCC never need this class and
 * their biomes are discovered automatically.
 */
public final class WccApi {

    public static final String MODID = "worldclimatecontroller";
    public static final int API_VERSION = 1;

    /** IMC key: sends an NBTTagCompound describing a biome descriptor (optional soft integration). */
    public static final String IMC_REGISTER_BIOME = "registerBiome";

    private WccApi() {}

    /** Explicitly registers a WCC biome descriptor with API priority (JSON overrides still take precedence). */
    public static void registerBiomeDescriptor(BiomeDescriptor descriptor) {
        BiomeRegistry.register(descriptor);
    }

    public static void unregisterOwner(String owner) {
        BiomeRegistry.removeOwner(owner);
    }

    public static void registerTemperatureModifier(TemperatureModifier modifier) {
        WorldClimate.registerModifier(modifier);
    }

    public static void registerGeneratorAdapter(GeneratorAdapter adapter) {
        GeneratorAdapters.register(adapter);
    }

    public static void registerPreviewProvider(PreviewDataProvider provider) {
        PreviewRegistry.register(provider);
    }
}
