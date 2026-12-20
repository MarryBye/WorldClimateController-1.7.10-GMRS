package com.marrybye.worldclimatecontroller.api;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;

import com.marrybye.worldclimatecontroller.Config;
import com.marrybye.worldclimatecontroller.catalog.GeneratorMode;
import com.marrybye.worldclimatecontroller.common.world.WccWorldRuntime;
import com.marrybye.worldclimatecontroller.common.world.WorldRuntimeRegistry;
import com.marrybye.worldclimatecontroller.core.ClimateMap;
import com.marrybye.worldclimatecontroller.core.ClimateParams;
import com.marrybye.worldclimatecontroller.core.ClimateRules;

/**
 * Public entry point for WCC's climate map and authoritative world temperature.
 *
 * <p>
 * Everything else in the modpack (RWG, Aqua Acrobatics, Snowfall, Neorism and WCC's own placement engine) queries
 * temperature, humidity, bands, snow and freezing through this class instead of reimplementing climate formulas. The
 * behavior by world mode is:
 * <ul>
 * <li>{@code WRAP}/{@code NATIVE} overworld: values come from the saved deterministic WCC climate map (seed, dimension
 * 0, saved algorithm version and variation).</li>
 * <li>{@code PASSIVE} overworld (including existing worlds without WCC data and the client before sync): values are
 * derived from the actual biome {@code temperature}/{@code rainfall} with slight 4-block smoothing, so a desert never
 * reports snow.</li>
 * <li>Unsupported dimensions (Nether, End, other dimensions): vanilla biome values are returned on vanilla's scale
 * and vanilla thresholds are used for snow/freezing.</li>
 * </ul>
 * WCC temperature scale is {@code [-1, 1]} (snow at {@code <= -0.30}, freezing at {@code <= -0.45}); vanilla
 * {@code biome.temperature} uses roughly {@code [0, 2]} with a snow threshold of 0.15. Mods that read
 * {@code biome.temperature} directly keep receiving vanilla values; use this API for WCC climate.
 */
public final class WorldClimate {

    public static final double VANILLA_SNOW_TEMPERATURE_MAX = 0.15D;
    private static final int SMOOTHING_RADIUS_BLOCKS = 4;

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
                if (size() > CACHE_LIMIT && eldest != null && eldest.getValue() != null) {
                    eldest.getValue()
                        .close();
                }
                return size() > CACHE_LIMIT;
            }
        });

    private static final List<TemperatureModifier> MODIFIERS = new CopyOnWriteArrayList<TemperatureModifier>();

    private final long seed;
    private final int variation;
    private final ClimateMap map;
    private final ClimateModel model;

    private WorldClimate(long seed, int variation) {
        this.seed = seed;
        this.variation = Math.max(0, Math.min(100, variation));
        this.map = new ClimateMap(seed, 0, new ClimateParams(ClimateParams.CURRENT_ALGORITHM_VERSION, this.variation));
        this.model = new ClimateModel(seed, this.variation, this.map);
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
        return (float) map.getTemperature(blockX, blockZ);
    }

    public float getHumidity(int blockX, int blockZ) {
        return (float) map.getHumidity(blockX, blockZ);
    }

    /** Smooth placement variation in {@code [0, 1]} for coherent weighted biome selection. */
    public float getPlacementVariation(int blockX, int blockZ) {
        return model.getPlacementVariation(blockX, blockZ);
    }

    public static float placementVariationForSeed(long seed, int blockX, int blockZ) {
        return forSeed(seed).getPlacementVariation(blockX, blockZ);
    }

    public int getTemperatureBand(int blockX, int blockZ) {
        return ClimateBands.temperatureBand(map.getTemperature(blockX, blockZ));
    }

    public int getHumidityBand(int blockX, int blockZ) {
        return ClimateBands.humidityBand(map.getHumidity(blockX, blockZ));
    }

    public ClimateSample sample(int blockX, int blockZ) {
        double[] out = new double[2];
        map.sampleClimate(blockX, blockZ, out);
        return new ClimateSample(blockX, blockZ, (float) out[0], (float) out[1]);
    }

    /**
     * Raw climate temperature adjusted for altitude using the canonical WCC climate map's altitude curve (cooling
     * starts above y=80), without world modifiers.
     */
    public float getTemperatureAtHeight(int blockX, int blockY, int blockZ) {
        return (float) map.getTemperatureAtHeight(blockX, blockY, blockZ);
    }

    public void sampleClimate(int blockX, int blockZ, float[] out) {
        double[] sample = new double[2];
        map.sampleClimate(blockX, blockZ, sample);
        if (out != null && out.length >= 2) {
            out[0] = (float) sample[0];
            out[1] = (float) sample[1];
        }
    }

    private void close() {
        map.close();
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
        if (!isOverworldClimate(world)) {
            return vanillaTemperatureAt(world, blockX, blockY, blockZ);
        }
        WccWorldRuntime runtime = WorldRuntimeRegistry.get(world);
        double temperature;
        if (runtime != null && runtime.usesWccClimate() && runtime.getClimateMap() != null) {
            temperature = runtime.getClimateMap()
                .getTemperatureAtHeight(blockX, blockY, blockZ);
            temperature = applyModifiers(world, blockX, blockY, blockZ, temperature);
        } else {
            double raw = smoothedBiomeValue(world, blockX, blockZ, true);
            temperature = ClimateRules.vanillaBiomeTemperatureToWcc(raw);
            temperature = applyModifiers(world, blockX, blockY, blockZ, temperature);
        }
        return (float) clamp(temperature);
    }

    public static float temperatureAtHeight(World world, int blockX, int blockY, int blockZ) {
        return temperatureAt(world, blockX, blockY, blockZ);
    }

    public static float temperatureAt(IBlockAccess access, World knownWorld, int blockX, int blockY, int blockZ) {
        World world = access instanceof World ? (World) access : knownWorld;
        return temperatureAt(world, blockX, blockY, blockZ);
    }

    /** Authoritative WCC humidity in [-1, 1] in overworld modes; vanilla rainfall in unsupported dimensions. */
    public static float humidityAt(World world, int blockX, int blockZ) {
        if (world == null) {
            return 0.0F;
        }
        if (!isOverworldClimate(world)) {
            BiomeGenBase biome = world.getBiomeGenForCoords(blockX, blockZ);
            return biome == null ? 0.0F : biome.rainfall;
        }
        WccWorldRuntime runtime = WorldRuntimeRegistry.get(world);
        double humidity;
        if (runtime != null && runtime.usesWccClimate() && runtime.getClimateMap() != null) {
            humidity = runtime.getClimateMap()
                .getHumidity(blockX, blockZ);
        } else {
            double raw = smoothedBiomeValue(world, blockX, blockZ, false);
            humidity = ClimateRules.vanillaRainfallToHumidity(raw);
        }
        return (float) clamp(humidity);
    }

    public static int bandAt(World world, int blockX, int blockZ) {
        if (!isOverworldClimate(world)) {
            BiomeGenBase biome = world == null ? null : world.getBiomeGenForCoords(blockX, blockZ);
            double vanilla = biome == null ? 0.5D : biome.temperature;
            return ClimateBands.temperatureBand(ClimateRules.vanillaBiomeTemperatureToWcc(vanilla));
        }
        return ClimateBands.temperatureBand(temperatureAt(world, blockX, 63, blockZ));
    }

    public static boolean isOverworldClimate(World world) {
        return world != null && world.provider != null && world.provider.dimensionId == 0 && !world.provider.hasNoSky;
    }

    /** WCC's single snow decision for worldgen, weather and seasonal overlays. */
    public static boolean isSnowyAt(World world, int blockX, int blockY, int blockZ) {
        if (world == null) {
            return false;
        }
        if (!isOverworldClimate(world)) {
            BiomeGenBase biome = world.getBiomeGenForCoords(blockX, blockZ);
            return biome != null
                && biome.getFloatTemperature(blockX, blockY, blockZ) <= (float) VANILLA_SNOW_TEMPERATURE_MAX;
        }
        WccWorldRuntime runtime = WorldRuntimeRegistry.get(world);
        if (runtime == null || !runtime.usesWccClimate()) {
            // PASSIVE: derive from actual biome metadata with smoothing; matches vanilla snow threshold.
            double raw = smoothedBiomeValue(world, blockX, blockZ, true);
            double mapped = ClimateRules.vanillaBiomeTemperatureToWcc(raw);
            mapped = applyModifiers(world, blockX, blockY, blockZ, mapped);
            return mapped <= ClimateBands.SNOW_TEMPERATURE_MAX;
        }
        return temperatureAt(world, blockX, blockY, blockZ) <= (float) ClimateBands.SNOW_TEMPERATURE_MAX;
    }

    /** WCC's single surface-water freezing decision. */
    public static boolean isFreezingAt(World world, int blockX, int blockY, int blockZ) {
        if (world == null) {
            return false;
        }
        if (!isOverworldClimate(world)) {
            BiomeGenBase biome = world.getBiomeGenForCoords(blockX, blockZ);
            return biome != null
                && biome.getFloatTemperature(blockX, blockY, blockZ) <= (float) VANILLA_SNOW_TEMPERATURE_MAX;
        }
        WccWorldRuntime runtime = WorldRuntimeRegistry.get(world);
        if (runtime == null || !runtime.usesWccClimate()) {
            // PASSIVE: preserve vanilla freeze threshold from actual biome temperature (with slight smoothing).
            return smoothedBiomeValue(world, blockX, blockZ, true) <= VANILLA_SNOW_TEMPERATURE_MAX;
        }
        return temperatureAt(world, blockX, blockY, blockZ) <= (float) ClimateBands.FREEZE_TEMPERATURE_MAX;
    }

    /**
     * Effective client weather-renderer temperature input on the legacy 1.7.10 comparison scale: snow conditions
     * return -1.0, rain conditions return 1.0. Vanilla's weather renderer and particle spawner compare this value
     * against 0.15, so both rain/snow selection points follow WCC's single snow decision instead of biome metadata.
     */
    public static float weatherTemperatureAt(World world, int blockX, int blockY, int blockZ) {
        return isSnowyAt(world, blockX, blockY, blockZ) ? -1.0F : 1.0F;
    }

    /** True when the runtime for this world is in WRAP or NATIVE mode (uses the WCC climate map). */
    public static boolean usesWccClimate(World world) {
        WccWorldRuntime runtime = WorldRuntimeRegistry.get(world);
        return runtime != null && runtime.usesWccClimate();
    }

    public static GeneratorMode modeOf(World world) {
        WccWorldRuntime runtime = WorldRuntimeRegistry.get(world);
        return runtime != null ? runtime.getMode() : GeneratorMode.PASSIVE;
    }

    private static float vanillaTemperatureAt(World world, int blockX, int blockY, int blockZ) {
        BiomeGenBase biome = world.getBiomeGenForCoords(blockX, blockZ);
        return biome == null ? 0.0F : biome.getFloatTemperature(blockX, blockY, blockZ);
    }

    private static double smoothedBiomeValue(World world, int blockX, int blockZ, boolean temperature) {
        double sum = 0.0D;
        int samples = 0;
        sum += sampleBiomeValue(world, blockX, blockZ, temperature);
        samples++;
        double[] offsets = { -SMOOTHING_RADIUS_BLOCKS, 0, SMOOTHING_RADIUS_BLOCKS };
        for (double offset : offsets) {
            if (offset == 0.0D) {
                continue;
            }
            sum += sampleBiomeValue(world, blockX + (int) offset, blockZ, temperature);
            sum += sampleBiomeValue(world, blockX, blockZ + (int) offset, temperature);
            samples += 2;
        }
        return sum / samples;
    }

    private static double sampleBiomeValue(World world, int blockX, int blockZ, boolean temperature) {
        try {
            BiomeGenBase biome = world.getBiomeGenForCoords(blockX, blockZ);
            if (biome == null) {
                return 0.5D;
            }
            return temperature ? biome.temperature : biome.rainfall;
        } catch (Throwable ignored) {
            return 0.5D;
        }
    }

    private static double applyModifiers(World world, int blockX, int blockY, int blockZ, double temperature) {
        float value = (float) temperature;
        for (TemperatureModifier modifier : MODIFIERS) {
            try {
                value = modifier.modifyTemperature(world, blockX, blockY, blockZ, value);
            } catch (Throwable ignored) {}
        }
        return value;
    }

    private static float clamp(float value) {
        return Math.max(-1.0F, Math.min(1.0F, value));
    }

    private static double clamp(double value) {
        return value < -1.0D ? -1.0D : (value > 1.0D ? 1.0D : value);
    }
}
