package com.marrybye.worldclimatecontroller.api;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.marrybye.worldclimatecontroller.Config;

/**
 * Public entry point for WCC's climate map and authoritative world temperature.
 *
 * <p>
 * Everything else in the modpack (RWG, Aqua Acrobatics, Snowfall, Neorism and WCC's own placement engine) queries
 * temperature, humidity, bands, snow and freezing through this class instead of reimplementing climate formulas.
 */
public final class WorldClimate {

    private static final int CACHE_LIMIT = 16;
    // Minecraft 26.4 Biome.getHeightAdjustedTemperature: cooling starts seaLevel + 17 (63 + 17 = 80), not at y=64,
    // with 0.05F / 40F per block plus the fixed TEMPERATURE_NOISE term.
    private static final int ALTITUDE_SEA_LEVEL = 63;
    private static final int ALTITUDE_SNOW_LEVEL = ALTITUDE_SEA_LEVEL + 17;
    private static final float ALTITUDE_LAPSE_PER_BLOCK = 0.05F / 40.0F;

    private static final Map<Long, WorldClimate> CACHE = Collections
        .synchronizedMap(new LinkedHashMap<Long, WorldClimate>(32, 0.75F, true) {

            @Override
            protected boolean removeEldestEntry(Map.Entry<Long, WorldClimate> eldest) {
                return size() > CACHE_LIMIT;
            }
        });

    private static final List<TemperatureModifier> MODIFIERS = new CopyOnWriteArrayList<TemperatureModifier>();

    private final long seed;
    private final int variation;
    private final ClimateModel model;

    private WorldClimate(long seed, int variation) {
        this.seed = seed;
        this.variation = Math.max(0, Math.min(100, variation));
        this.model = new ClimateModel(seed, this.variation);
    }

    public static WorldClimate forSeed(long seed) {
        return forSeed(seed, Config.climateVariation);
    }

    public static WorldClimate forSeed(long seed, int variation) {
        int safeVariation = Math.max(0, Math.min(100, variation));
        long cacheKey = seed ^ ((long) safeVariation << 56);
        synchronized (CACHE) {
            WorldClimate existing = CACHE.get(cacheKey);
            if (existing != null && existing.seed == seed && existing.variation == safeVariation) {
                return existing;
            }
            WorldClimate created = new WorldClimate(seed, safeVariation);
            CACHE.put(cacheKey, created);
            return created;
        }
    }

    public static WorldClimate forWorld(World world) {
        return forSeed(worldSeed(world));
    }

    public static long worldSeed(World world) {
        if (world == null) {
            return 0L;
        }
        try {
            if (world.getWorldInfo() != null) {
                return world.getWorldInfo()
                    .getSeed();
            }
        } catch (Throwable ignored) {}
        try {
            return world.getSeed();
        } catch (Throwable ignored) {
            return 0L;
        }
    }

    public long getSeed() {
        return seed;
    }

    public int getVariation() {
        return variation;
    }

    public ClimateModel getModel() {
        return model;
    }

    public float getTemperature(int blockX, int blockZ) {
        return model.getTemperature(blockX, blockZ);
    }

    public float getHumidity(int blockX, int blockZ) {
        return model.getHumidity(blockX, blockZ);
    }

    /** Smooth placement variation in {@code [0, 1]} for coherent weighted biome selection. */
    public float getPlacementVariation(int blockX, int blockZ) {
        return model.getPlacementVariation(blockX, blockZ);
    }

    public static float placementVariationForSeed(long seed, int blockX, int blockZ) {
        return forSeed(seed).getPlacementVariation(blockX, blockZ);
    }

    public int getTemperatureBand(int blockX, int blockZ) {
        return ClimateBands.temperatureBand(model.getTemperature(blockX, blockZ));
    }

    public int getHumidityBand(int blockX, int blockZ) {
        return ClimateBands.humidityBand(model.getHumidity(blockX, blockZ));
    }

    public ClimateSample sample(int blockX, int blockZ) {
        float[] out = new float[2];
        model.sampleClimate(blockX, blockZ, out);
        return new ClimateSample(blockX, blockZ, out[0], out[1]);
    }

    /**
     * Raw climate temperature adjusted for altitude using Minecraft 26.4's
     * {@code Biome.getHeightAdjustedTemperature} formula, without world modifiers.
     */
    public float getTemperatureAtHeight(int blockX, int blockY, int blockZ) {
        float temperature = model.getTemperature(blockX, blockZ);
        if (blockY > ALTITUDE_SNOW_LEVEL) {
            float noise = model.getHeightTemperatureNoise(blockX, blockZ);
            temperature -= (noise + (float) blockY - ALTITUDE_SNOW_LEVEL) * ALTITUDE_LAPSE_PER_BLOCK;
        }
        return clamp(temperature);
    }

    public void sampleClimate(int blockX, int blockZ, float[] out) {
        model.sampleClimate(blockX, blockZ, out);
    }

    // ---------------------------------------------------------------------
    // World temperature, modifiers, snow and freezing
    // ---------------------------------------------------------------------

    public static void registerModifier(TemperatureModifier modifier) {
        if (modifier != null) {
            MODIFIERS.add(modifier);
        }
    }

    public static List<TemperatureModifier> getModifiers() {
        return Collections.unmodifiableList(new ArrayList<TemperatureModifier>(MODIFIERS));
    }

    /** Authoritative raw climate temperature at a world position, including registered modifiers. */
    public static float temperatureAt(World world, int blockX, int blockY, int blockZ) {
        if (world == null) {
            return 0.0F;
        }
        WorldClimate climate = forWorld(world);
        float temperature = climate.getTemperatureAtHeight(blockX, blockY, blockZ);
        for (TemperatureModifier modifier : MODIFIERS) {
            try {
                temperature = modifier.modifyTemperature(world, blockX, blockY, blockZ, temperature);
            } catch (Throwable ignored) {}
        }
        return clamp(temperature);
    }

    public static float temperatureAtHeight(World world, int blockX, int blockY, int blockZ) {
        return temperatureAt(world, blockX, blockY, blockZ);
    }

    public static float temperatureAt(IBlockAccess access, World knownWorld, int blockX, int blockY, int blockZ) {
        World world = access instanceof World ? (World) access : knownWorld;
        return temperatureAt(world, blockX, blockY, blockZ);
    }

    public static int bandAt(World world, int blockX, int blockZ) {
        return forWorld(world).getTemperatureBand(blockX, blockZ);
    }

    public static boolean isOverworldClimate(World world) {
        return world != null && world.provider != null && world.provider.dimensionId == 0 && !world.provider.hasNoSky;
    }

    /** WCC's single snow decision for worldgen, weather and seasonal overlays. */
    public static boolean isSnowyAt(World world, int blockX, int blockY, int blockZ) {
        if (!isOverworldClimate(world)) {
            return false;
        }
        return temperatureAt(world, blockX, blockY, blockZ) <= ClimateBands.SNOW_TEMPERATURE_MAX;
    }

    /** WCC's single surface-water freezing decision. */
    public static boolean isFreezingAt(World world, int blockX, int blockY, int blockZ) {
        if (!isOverworldClimate(world)) {
            return false;
        }
        return temperatureAt(world, blockX, blockY, blockZ) <= ClimateBands.FREEZE_TEMPERATURE_MAX;
    }

    /**
     * Effective client weather-renderer temperature input on the legacy 1.7.10 comparison scale: snow conditions
     * return -1.0, rain conditions return 1.0. Vanilla's weather renderer and particle spawner compare this value
     * against 0.15, so both rain/snow selection points follow WCC's single snow decision instead of biome metadata.
     */
    public static float weatherTemperatureAt(World world, int blockX, int blockY, int blockZ) {
        return isSnowyAt(world, blockX, blockY, blockZ) ? -1.0F : 1.0F;
    }

    private static float clamp(float value) {
        return Math.max(-1.0F, Math.min(1.0F, value));
    }
}
