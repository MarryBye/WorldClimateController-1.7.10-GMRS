package com.marrybye.worldclimatecontroller.common.autotest;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.biome.WorldChunkManager;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.gen.ChunkProviderServer;
import net.minecraft.world.storage.WorldInfo;
import net.minecraftforge.common.DimensionManager;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/**
 * Headless autotest mode enabled only by {@code -Dwcc.autotest=<reportDir>}. After the server finishes loading it
 * forces chunk generation around spawn and configured points, writes audit.json/catalog.json/done.marker and shuts the
 * server down. In normal gameplay (system property absent) it is never registered and has no effect.
 */
public final class AutotestProbe {

    private static final String PROP_DIR = "wcc.autotest";
    private static final String PROP_RADIUS = "wcc.autotest.radius";
    private static final String PROP_POINTS = "wcc.autotest.points";
    private static final String PROP_DIMENSIONS = "wcc.autotest.dimensions";
    private static final String ENV_BRIDGE_CLASS = "com.marrybye.worldclimatecontroller.common.autotest.WccAutotestBridge";
    private static final Charset UTF_8 = Charset.forName("UTF-8");

    private static boolean registered;

    private final File reportDir;
    private final int radiusChunks;
    private final List<int[]> extraPoints;
    private final boolean sampleDimensions;
    private boolean started;
    private boolean finished;
    private int ticksSeen;

    private AutotestProbe(File reportDir, int radiusChunks, List<int[]> extraPoints, boolean sampleDimensions) {
        this.reportDir = reportDir;
        this.radiusChunks = radiusChunks;
        this.extraPoints = extraPoints;
        this.sampleDimensions = sampleDimensions;
    }

    /**
     * Registers the probe only when the autotest system property is present. Safe to call from every mod entry point.
     */
    public static void registerIfEnabled() {
        if (registered) {
            return;
        }
        String dir = System.getProperty(PROP_DIR);
        if (dir == null || dir.trim()
            .isEmpty()) {
            return;
        }
        registered = true;
        File reportDir = new File(dir.trim());
        int radius = parseInt(System.getProperty(PROP_RADIUS), 2);
        radius = Math.max(0, Math.min(16, radius));
        List<int[]> points = parsePoints(System.getProperty(PROP_POINTS));
        boolean dimensions = !"false".equalsIgnoreCase(System.getProperty(PROP_DIMENSIONS, "true"));
        FMLCommonHandler.instance()
            .bus()
            .register(new AutotestProbe(reportDir, radius, points, dimensions));
        System.out.println(
            "[wcc-autotest] registered reportDir=" + reportDir
                .getAbsolutePath() + " radius=" + radius + " points=" + points.size() + " dimensions=" + dimensions);
    }

    /**
     * Manual debug helper for {@code /wcc_pregen [radius]}: forces generation of the same chunk square around spawn
     * that the headless autotest probe uses, without writing report files or shutting the server down. Returns a short
     * operational summary for chat/log output.
     */
    public static String forcePregen(World world, int radiusChunks) {
        if (world == null) {
            return "no overworld";
        }
        int radius = Math.max(0, Math.min(16, radiusChunks));
        WorldInfo info = world.getWorldInfo();
        int spawnX = info != null ? info.getSpawnX() : 0;
        int spawnZ = info != null ? info.getSpawnZ() : 0;
        List<int[]> targets = new ArrayList<int[]>();
        targets.add(new int[] { spawnX, spawnZ });
        Set<Long> keys = collectChunkKeys(targets, radius);
        GenerationResult result = generateChunks(world, keys);
        double totalMs = 0.0D;
        for (Double duration : result.durationsMs) {
            totalMs += duration.doubleValue();
        }
        double avgMs = result.durationsMs.isEmpty() ? 0.0D : totalMs / result.durationsMs.size();
        return "chunks=" + result.chunks.size()
            + ", failed="
            + result.failedChunks
            + ", radius="
            + radius
            + ", avg_ms="
            + AutotestJson.fixed(avgMs, 3)
            + (result.exceptions.isEmpty() ? "" : ", exceptions=" + result.exceptions.size());
    }

    private static List<int[]> parsePoints(String raw) {
        List<int[]> result = new ArrayList<int[]>();
        if (raw == null) {
            return result;
        }
        String[] parts = raw.split(";");
        for (String part : parts) {
            String trimmed = part.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            String[] pair = trimmed.split(",");
            if (pair.length != 2) {
                System.out.println("[wcc-autotest] ignoring malformed point: " + trimmed);
                continue;
            }
            int x = parseInt(pair[0].trim(), Integer.MIN_VALUE);
            int z = parseInt(pair[1].trim(), Integer.MIN_VALUE);
            if (x == Integer.MIN_VALUE || z == Integer.MIN_VALUE) {
                System.out.println("[wcc-autotest] ignoring malformed point: " + trimmed);
                continue;
            }
            result.add(new int[] { x, z });
        }
        return result;
    }

    private static int parseInt(String raw, int fallback) {
        if (raw == null) {
            return fallback;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event == null || event.phase != TickEvent.Phase.END || finished) {
            return;
        }
        if (!started) {
            ticksSeen++;
            if (ticksSeen < 3) {
                return;
            }
            started = true;
            runOnce();
            finished = true;
        }
    }

    private void runOnce() {
        int code = 1;
        String fatal = null;
        try {
            code = runProbe();
        } catch (Throwable throwable) {
            fatal = stackTrace(throwable);
            System.out.println("[wcc-autotest] FATAL: " + throwable);
            throwable.printStackTrace(System.out);
            try {
                writeFailureAudit(fatal);
            } catch (Throwable ignored) {}
            code = 1;
        }
        try {
            writeDoneMarker(code, fatal);
        } catch (Throwable throwable) {
            System.out.println("[wcc-autotest] failed to write done.marker: " + throwable);
        }
        try {
            MinecraftServer server = MinecraftServer.getServer();
            if (server != null) {
                server.initiateShutdown();
            }
        } catch (Throwable throwable) {
            System.out.println("[wcc-autotest] failed to initiate shutdown: " + throwable);
        }
    }

    private int runProbe() throws Exception {
        if (!reportDir.isDirectory() && !reportDir.mkdirs() && !reportDir.isDirectory()) {
            throw new IllegalStateException("Cannot create autotest report directory " + reportDir);
        }
        MinecraftServer server = MinecraftServer.getServer();
        World world = DimensionManager.getWorld(0);
        if (server == null || world == null) {
            throw new IllegalStateException("Server or overworld is not available");
        }
        long seed = world.getSeed();
        WorldInfo info = world.getWorldInfo();
        String worldTypeId = info != null && info.getTerrainType() != null ? info.getTerrainType()
            .getWorldTypeName() : "default";
        int spawnX = info != null ? info.getSpawnX() : 0;
        int spawnZ = info != null ? info.getSpawnZ() : 0;

        AutotestEnvironment env = loadEnvironment();
        List<int[]> targets = new ArrayList<int[]>();
        targets.add(new int[] { spawnX, spawnZ });
        targets.addAll(extraPoints);

        Set<Long> mainChunkKeys = collectChunkKeys(targets, radiusChunks);
        GenerationResult generation = generateChunks(world, mainChunkKeys);
        Metrics metrics = computeMetrics(world, generation, env);
        metrics.spawnBiome = spawnBiome(world, spawnX, spawnZ, env);
        metrics.spawnX = spawnX;
        metrics.spawnZ = spawnZ;

        System.out.println(
            "[wcc-autotest] generated " + metrics.chunksGenerated
                + " chunks, avg="
                + AutotestJson.fixed(metrics.avgMs, 3)
                + "ms p95="
                + AutotestJson.fixed(metrics.p95Ms, 3)
                + "ms, present="
                + metrics.biomeCountPresent
                + ", exceptions="
                + generation.exceptions.size());
        for (String exception : generation.exceptions) {
            System.out.println("[wcc-autotest] generation exception: " + exception);
        }

        File catalogFile = new File(reportDir, "catalog.json");
        writeText(catalogFile, env.catalogJson(worldTypeId));
        String auditJson = buildAuditJson(
            world,
            seed,
            worldTypeId,
            env,
            metrics,
            generation,
            targets,
            sampleDimensions,
            spawnX,
            spawnZ);
        writeText(new File(reportDir, "audit.json"), auditJson);
        return generation.exceptions.isEmpty() ? 0 : 2;
    }

    private static AutotestEnvironment loadEnvironment() {
        try {
            Class<?> bridge = Class.forName(ENV_BRIDGE_CLASS);
            Object value = bridge.getMethod("create")
                .invoke(null);
            if (value instanceof AutotestEnvironment) {
                return (AutotestEnvironment) value;
            }
        } catch (Throwable ignored) {}
        return new BaselineEnvironment();
    }

    private static Set<Long> collectChunkKeys(List<int[]> targets, int radius) {
        Set<Long> keys = new LinkedHashSet<Long>();
        for (int[] target : targets) {
            int centerChunkX = Math.floorDiv(target[0], 16);
            int centerChunkZ = Math.floorDiv(target[1], 16);
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    keys.add(chunkKey(centerChunkX + dx, centerChunkZ + dz));
                }
            }
        }
        return keys;
    }

    private static long chunkKey(int cx, int cz) {
        return (((long) cx) << 32) | (cz & 0xffffffffL);
    }

    private static int keyX(long key) {
        return (int) (key >> 32);
    }

    private static int keyZ(long key) {
        return (int) key;
    }

    private static final class GenerationResult {

        final LinkedHashMap<Long, Chunk> chunks = new LinkedHashMap<Long, Chunk>();
        final List<Double> durationsMs = new ArrayList<Double>();
        final List<String> exceptions = new ArrayList<String>();
        int failedChunks;
    }

    private static GenerationResult generateChunks(World world, Set<Long> chunkKeys) {
        GenerationResult result = new GenerationResult();
        ChunkProviderServer provider = (ChunkProviderServer) world.getChunkProvider();
        for (Long boxed : chunkKeys) {
            long key = boxed.longValue();
            int cx = keyX(key);
            int cz = keyZ(key);
            long start = System.nanoTime();
            try {
                Chunk chunk = provider.loadChunk(cx, cz);
                double elapsedMs = (System.nanoTime() - start) / 1000000.0D;
                if (chunk == null) {
                    result.failedChunks++;
                    result.exceptions.add("chunk " + cx + "," + cz + " returned null");
                    continue;
                }
                result.chunks.put(boxed, chunk);
                result.durationsMs.add(Double.valueOf(elapsedMs));
            } catch (Throwable throwable) {
                result.failedChunks++;
                result.exceptions.add("chunk " + cx + "," + cz + ": " + throwable);
            }
        }
        return result;
    }

    private static final class BiomeInfo {

        final BiomeGenBase biome;
        final String label;
        final String terrainClass;
        final String role;
        final String provenance;
        final boolean accepted;

        BiomeInfo(BiomeGenBase biome, AutotestEnvironment env) {
            this.biome = biome;
            this.label = biome == null ? "null"
                : (biome.biomeName == null ? "unknown" : biome.biomeName) + "#" + biome.biomeID;
            String terrain = biome == null ? null : env.terrainClass(biome);
            this.terrainClass = terrain != null ? terrain : fallbackTerrainClass(biome);
            String envRole = biome == null ? null : env.role(biome);
            this.role = envRole != null ? envRole : fallbackRole(biome);
            this.provenance = biome == null ? null : env.provenance(biome);
            this.accepted = biome != null && env.isAccepted(biome);
        }
    }

    private static String fallbackRole(BiomeGenBase biome) {
        if (biome == null) {
            return "LAND";
        }
        if (biome == BiomeGenBase.ocean || biome == BiomeGenBase.deepOcean || biome == BiomeGenBase.frozenOcean) {
            return biome == BiomeGenBase.deepOcean ? "DEEP_OCEAN" : "OCEAN";
        }
        if (biome == BiomeGenBase.river || biome == BiomeGenBase.frozenRiver) {
            return "RIVER";
        }
        String name = biome.biomeName == null ? "" : biome.biomeName.toLowerCase(Locale.ROOT);
        if (name.contains("deep ocean")) {
            return "DEEP_OCEAN";
        }
        if (name.contains("ocean")) {
            return "OCEAN";
        }
        if (name.contains("river")) {
            return "RIVER";
        }
        return "LAND";
    }

    private static String fallbackTerrainClass(BiomeGenBase biome) {
        if (biome == null) {
            return "PLAINS";
        }
        String role = fallbackRole(biome);
        if ("DEEP_OCEAN".equals(role)) {
            return "DEEP_OCEAN";
        }
        if ("OCEAN".equals(role)) {
            return "OCEAN";
        }
        if ("RIVER".equals(role) || "COAST".equals(role)) {
            return "SHORE";
        }
        float root = biome.rootHeight;
        float variation = biome.heightVariation;
        if (root >= 0.65F || variation >= 0.45F) {
            return "MOUNTAINS";
        }
        if (root >= 0.35F || variation >= 0.25F) {
            return "HILLS";
        }
        if (root <= -0.35F) {
            return "SHORE";
        }
        return "PLAINS";
    }

    private static final class HeightStats {

        final Map<String, Integer> buckets = new LinkedHashMap<String, Integer>();
        final List<Integer> values = new ArrayList<Integer>();
        int edges;
        int gt8;
        int gt16;
        int gt24;
        long sum;
        int max;

        HeightStats() {
            buckets.put("0-3", Integer.valueOf(0));
            buckets.put("4-7", Integer.valueOf(0));
            buckets.put("8-15", Integer.valueOf(0));
            buckets.put("16-23", Integer.valueOf(0));
            buckets.put("24+", Integer.valueOf(0));
        }

        void add(int value) {
            edges++;
            values.add(Integer.valueOf(value));
            sum += value;
            if (value > max) {
                max = value;
            }
            if (value >= 8) {
                gt8++;
            }
            if (value >= 16) {
                gt16++;
            }
            if (value >= 24) {
                gt24++;
            }
            String bucket = value <= 3 ? "0-3"
                : value <= 7 ? "4-7" : value <= 15 ? "8-15" : value <= 23 ? "16-23" : "24+";
            Integer old = buckets.get(bucket);
            buckets.put(bucket, Integer.valueOf(old == null ? 1 : old.intValue() + 1));
        }

        double mean() {
            return edges == 0 ? 0.0D : (double) sum / (double) edges;
        }

        int percentile(double fraction) {
            if (values.isEmpty()) {
                return 0;
            }
            List<Integer> sorted = new ArrayList<Integer>(values);
            Collections.sort(sorted);
            int index = (int) Math.ceil(sorted.size() * fraction) - 1;
            if (index < 0) {
                index = 0;
            }
            if (index >= sorted.size()) {
                index = sorted.size() - 1;
            }
            return sorted.get(index)
                .intValue();
        }
    }

    private static final class Metrics {

        int chunksGenerated;
        int chunksFailed;
        double avgMs;
        double p95Ms;
        double maxMs;
        double totalMs;
        int totalColumns;
        int biomeCountPresent;
        int biomeCountCandidates;
        final Map<String, Integer> biomeCounts = new TreeMap<String, Integer>();
        final Map<String, Integer> unknownBiomes = new TreeMap<String, Integer>();
        final IdentityHashMap<BiomeGenBase, BiomeInfo> biomeInfo = new IdentityHashMap<BiomeGenBase, BiomeInfo>();
        int oceanOnLand;
        int landInWater;
        final Map<String, Integer> oceanOnLandByBiome = new TreeMap<String, Integer>();
        final Map<String, Integer> landInWaterByBiome = new TreeMap<String, Integer>();
        final List<String> oceanOnLandSamples = new ArrayList<String>();
        final List<String> landInWaterSamples = new ArrayList<String>();
        int profileMismatch;
        int forbiddenAdjacency;
        final List<String> forbiddenSamples = new ArrayList<String>();
        final HeightStats heightStats = new HeightStats();
        final HeightStats chunkBoundaryHeightStats = new HeightStats();
        final Map<String, HeightStats> heightStatsByClassPair = new TreeMap<String, HeightStats>();
        final Map<String, String> chunkHashes = new TreeMap<String, String>();
        final Map<String, String> chunkBiomeHashes = new TreeMap<String, String>();
        String determinismHash = "";
        String spawnBiome = "";
        String spawnRole = "";
        int spawnHeight = -1;
        boolean spawnSuitable;
        int spawnX;
        int spawnZ;
        int memoryUsedMb;
        int memoryMaxMb;
    }

    private static Metrics computeMetrics(World world, GenerationResult generation, AutotestEnvironment env) {
        Metrics metrics = new Metrics();
        metrics.chunksGenerated = generation.chunks.size();
        metrics.chunksFailed = generation.failedChunks;
        List<Double> durations = new ArrayList<Double>(generation.durationsMs);
        Collections.sort(durations);
        double sum = 0.0D;
        for (Double duration : durations) {
            sum += duration.doubleValue();
        }
        metrics.totalMs = sum;
        metrics.avgMs = durations.isEmpty() ? 0.0D : sum / durations.size();
        metrics.maxMs = durations.isEmpty() ? 0.0D
            : durations.get(durations.size() - 1)
                .doubleValue();
        metrics.p95Ms = percentile(durations, 0.95D);
        Runtime runtime = Runtime.getRuntime();
        metrics.memoryUsedMb = (int) ((runtime.totalMemory() - runtime.freeMemory()) / (1024L * 1024L));
        metrics.memoryMaxMb = (int) (runtime.maxMemory() / (1024L * 1024L));
        metrics.biomeCountCandidates = env.candidateCount();

        List<Long> sortedKeys = new ArrayList<Long>(generation.chunks.keySet());
        Collections.sort(sortedKeys, new Comparator<Long>() {

            @Override
            public int compare(Long left, Long right) {
                int lx = keyX(left.longValue());
                int rx = keyX(right.longValue());
                if (lx != rx) {
                    return lx < rx ? -1 : 1;
                }
                int lz = keyZ(left.longValue());
                int rz = keyZ(right.longValue());
                return lz == rz ? 0 : (lz < rz ? -1 : 1);
            }
        });
        double[][] chunkBiomeData = new double[sortedKeys.size()][];
        int[][] chunkIds = new int[sortedKeys.size()][];
        int[][] chunkHeights = new int[sortedKeys.size()][];
        String[][] chunkTerrain = new String[sortedKeys.size()][];
        String[][] chunkRole = new String[sortedKeys.size()][];
        WorldChunkManager manager = world.getWorldChunkManager();
        long determinism = 0xcbf29ce484222325L;
        for (int index = 0; index < sortedKeys.size(); index++) {
            long key = sortedKeys.get(index)
                .longValue();
            int cx = keyX(key);
            int cz = keyZ(key);
            Chunk chunk = generation.chunks.get(Long.valueOf(key));
            int[] ids = new int[256];
            int[] heights = new int[256];
            String[] terrain = new String[256];
            String[] roles = new String[256];
            long chunkHash = 0xcbf29ce484222325L;
            long chunkBiomeHash = 0xcbf29ce484222325L;
            chunkHash = mixLong(chunkHash, cx);
            chunkHash = mixLong(chunkHash, cz);
            chunkBiomeHash = mixLong(chunkBiomeHash, cx);
            chunkBiomeHash = mixLong(chunkBiomeHash, cz);
            for (int lz = 0; lz < 16; lz++) {
                for (int lx = 0; lx < 16; lx++) {
                    int i = lx + lz * 16;
                    BiomeGenBase biome = chunk.getBiomeGenForWorldCoords(lx, lz, manager);
                    int id = biome == null ? -1 : biome.biomeID;
                    int height = chunk.getHeightValue(lx, lz);
                    ids[i] = id;
                    heights[i] = height;
                    BiomeInfo info = biome == null ? null : biomeInfo(metrics, biome, env);
                    terrain[i] = info == null ? "PLAINS" : info.terrainClass;
                    roles[i] = info == null ? "LAND" : info.role;
                    String label = info == null ? "null" : info.label;
                    Integer oldCount = metrics.biomeCounts.get(label);
                    metrics.biomeCounts.put(label, Integer.valueOf(oldCount == null ? 1 : oldCount.intValue() + 1));
                    metrics.totalColumns++;
                    if (info != null && !info.accepted) {
                        Integer unknown = metrics.unknownBiomes.get(label);
                        metrics.unknownBiomes.put(label, Integer.valueOf(unknown == null ? 1 : unknown.intValue() + 1));
                    }
                    if (isWaterRole(roles[i]) && height > 63) {
                        metrics.oceanOnLand++;
                        increment(metrics.oceanOnLandByBiome, label);
                        if (metrics.oceanOnLandSamples.size() < 20) {
                            metrics.oceanOnLandSamples
                                .add(label + " at " + (cx * 16 + lx) + "," + (cz * 16 + lz) + " h=" + height);
                        }
                    }
                    if ("LAND".equals(roles[i]) && height < 63) {
                        metrics.landInWater++;
                        increment(metrics.landInWaterByBiome, label);
                        if (metrics.landInWaterSamples.size() < 20) {
                            metrics.landInWaterSamples
                                .add(label + " at " + (cx * 16 + lx) + "," + (cz * 16 + lz) + " h=" + height);
                        }
                    }
                    if (biome != null) {
                        double expected = 64.0D + (double) biome.rootHeight * 40.0D;
                        if (Math.abs((double) height - expected) > 32.0D) {
                            metrics.profileMismatch++;
                        }
                    }
                    chunkHash = mixLong(chunkHash, id);
                    chunkHash = mixLong(chunkHash, height);
                    chunkBiomeHash = mixLong(chunkBiomeHash, id);
                    determinism = mixLong(determinism, id);
                }
            }
            // Determinism hash also mixes chunk coordinates and walks columns in a fixed order (z, then x).
            determinism = mixLong(determinism, cx);
            determinism = mixLong(determinism, cz);
            metrics.chunkHashes.put(cx + "," + cz, Long.toHexString(chunkHash));
            metrics.chunkBiomeHashes.put(cx + "," + cz, Long.toHexString(chunkBiomeHash));
            chunkIds[index] = ids;
            chunkHeights[index] = heights;
            chunkTerrain[index] = terrain;
            chunkRole[index] = roles;
        }
        metrics.biomeCountPresent = metrics.biomeCounts.size();
        metrics.determinismHash = Long.toHexString(determinism);

        Map<Long, Integer> keyToIndex = new HashMap<Long, Integer>();
        for (int i = 0; i < sortedKeys.size(); i++) {
            keyToIndex.put(sortedKeys.get(i), Integer.valueOf(i));
        }
        for (int index = 0; index < sortedKeys.size(); index++) {
            long key = sortedKeys.get(index)
                .longValue();
            int cx = keyX(key);
            int cz = keyZ(key);
            Chunk chunk = generation.chunks.get(Long.valueOf(key));
            for (int lz = 0; lz < 16; lz++) {
                for (int lx = 0; lx < 16; lx++) {
                    int i = lx + lz * 16;
                    checkNeighbor(
                        metrics,
                        generation,
                        world,
                        index,
                        keyToIndex,
                        chunkIds,
                        chunkHeights,
                        chunkTerrain,
                        cx,
                        cz,
                        lx,
                        lz,
                        chunk,
                        chunkIds[index][i],
                        chunkHeights[index][i],
                        chunkTerrain[index][i],
                        true);
                    checkNeighbor(
                        metrics,
                        generation,
                        world,
                        index,
                        keyToIndex,
                        chunkIds,
                        chunkHeights,
                        chunkTerrain,
                        cx,
                        cz,
                        lx,
                        lz,
                        chunk,
                        chunkIds[index][i],
                        chunkHeights[index][i],
                        chunkTerrain[index][i],
                        false);
                }
            }
        }
        return metrics;
    }

    private static void checkNeighbor(Metrics metrics, GenerationResult generation, World world, int index,
        Map<Long, Integer> keyToIndex, int[][] chunkIds, int[][] chunkHeights, String[][] chunkTerrain, int cx, int cz,
        int lx, int lz, Chunk chunk, int biomeA, int heightA, String terrainA, boolean right) {
        int nx = lx + (right ? 1 : 0);
        int nz = lz + (right ? 0 : 1);
        int ncx = cx;
        int ncz = cz;
        if (nx >= 16) {
            nx = 0;
            ncx++;
        }
        if (nz >= 16) {
            nz = 0;
            ncz++;
        }
        boolean crossesChunk = ncx != cx || ncz != cz;
        Integer neighborIndex = keyToIndex.get(Long.valueOf(chunkKey(ncx, ncz)));
        if (neighborIndex == null) {
            return;
        }
        int neighborSlot = nx + nz * 16;
        int biomeB = chunkIds[neighborIndex.intValue()][neighborSlot];
        if (biomeA == biomeB) {
            return;
        }
        int heightB = chunkHeights[neighborIndex.intValue()][neighborSlot];
        String terrainB = chunkTerrain[neighborIndex.intValue()][neighborSlot];
        int diff = Math.abs(heightA - heightB);
        metrics.heightStats.add(diff);
        if (crossesChunk) {
            metrics.chunkBoundaryHeightStats.add(diff);
        }
        String pair = terrainA.compareTo(terrainB) <= 0 ? terrainA + "|" + terrainB : terrainB + "|" + terrainA;
        HeightStats pairStats = metrics.heightStatsByClassPair.get(pair);
        if (pairStats == null) {
            pairStats = new HeightStats();
            metrics.heightStatsByClassPair.put(pair, pairStats);
        }
        pairStats.add(diff);

        BiomeGenBase a = BiomeGenBase.getBiome(biomeA);
        BiomeGenBase b = BiomeGenBase.getBiome(biomeB);
        if (a != null && b != null) {
            float tempA = a.temperature;
            float tempB = b.temperature;
            boolean hotCold = (tempA >= 1.5F && tempB <= 0.15F) || (tempB >= 1.5F && tempA <= 0.15F);
            if (hotCold) {
                metrics.forbiddenAdjacency++;
                if (metrics.forbiddenSamples.size() < 20) {
                    int blockX = cx * 16 + lx;
                    int blockZ = cz * 16 + lz;
                    metrics.forbiddenSamples.add(
                        label(a) + "(" + tempA + ") x " + label(b) + "(" + tempB + ") at " + blockX + "," + blockZ);
                }
            }
        }
    }

    private static void increment(Map<String, Integer> map, String key) {
        Integer old = map.get(key);
        map.put(key, Integer.valueOf(old == null ? 1 : old.intValue() + 1));
    }

    private static BiomeInfo biomeInfo(Metrics metrics, BiomeGenBase biome, AutotestEnvironment env) {
        BiomeInfo info = metrics.biomeInfo.get(biome);
        if (info == null) {
            info = new BiomeInfo(biome, env);
            metrics.biomeInfo.put(biome, info);
        }
        return info;
    }

    private static boolean isWaterRole(String role) {
        return "OCEAN".equals(role) || "DEEP_OCEAN".equals(role);
    }

    private static String label(BiomeGenBase biome) {
        return biome == null ? "null" : (biome.biomeName == null ? "unknown" : biome.biomeName) + "#" + biome.biomeID;
    }

    private static String spawnBiome(World world, int spawnX, int spawnZ, AutotestEnvironment env) {
        return label(world.getBiomeGenForCoords(spawnX, spawnZ));
    }

    private static String spawnRole(World world, int spawnX, int spawnZ, AutotestEnvironment env) {
        BiomeGenBase biome = world.getBiomeGenForCoords(spawnX, spawnZ);
        if (biome == null) {
            return "LAND";
        }
        String value = env.role(biome);
        return value != null ? value : fallbackRole(biome);
    }

    private static double percentile(List<Double> sorted, double fraction) {
        if (sorted.isEmpty()) {
            return 0.0D;
        }
        int index = (int) Math.ceil(sorted.size() * fraction) - 1;
        if (index < 0) {
            index = 0;
        }
        if (index >= sorted.size()) {
            index = sorted.size() - 1;
        }
        return sorted.get(index)
            .doubleValue();
    }

    private static long mixLong(long hash, long value) {
        for (int shift = 0; shift < 64; shift += 8) {
            hash ^= (value >>> shift) & 0xffL;
            hash *= 0x100000001B3L;
        }
        return hash;
    }

    private String buildAuditJson(World world, long seed, String worldTypeId, AutotestEnvironment env, Metrics metrics,
        GenerationResult generation, List<int[]> targets, boolean sampleDimensions, int spawnX, int spawnZ) {
        StringBuilder out = new StringBuilder(8192);
        out.append("{\n");
        fieldString(out, 1, "mode", env.mode(), true);
        fieldString(out, 1, "reason", env.reason(), true);
        fieldString(out, 1, "adapter", env.adapterId(), true);
        fieldString(out, 1, "catalog_hash", env.catalogHash(), true);
        fieldString(out, 1, "world_type", worldTypeId, true);
        out.append(AutotestJson.indent(1))
            .append("\"seed\": ")
            .append(seed)
            .append(",\n");
        out.append(AutotestJson.indent(1))
            .append("\"radius_chunks\": ")
            .append(radiusChunks)
            .append(",\n");
        out.append(AutotestJson.indent(1))
            .append("\"targets\": [");
        for (int i = 0; i < targets.size(); i++) {
            if (i > 0) {
                out.append(", ");
            }
            out.append("{\"x\": ")
                .append(targets.get(i)[0])
                .append(", \"z\": ")
                .append(targets.get(i)[1])
                .append("}");
        }
        out.append("],\n");
        out.append(AutotestJson.indent(1))
            .append("\"chunks_generated\": ")
            .append(metrics.chunksGenerated)
            .append(",\n");
        out.append(AutotestJson.indent(1))
            .append("\"chunks_failed\": ")
            .append(metrics.chunksFailed)
            .append(",\n");
        out.append(AutotestJson.indent(1))
            .append("\"time_ms_per_chunk\": {\"avg\": ")
            .append(AutotestJson.fixed(metrics.avgMs, 3))
            .append(", \"p95\": ")
            .append(AutotestJson.fixed(metrics.p95Ms, 3))
            .append(", \"max\": ")
            .append(AutotestJson.fixed(metrics.maxMs, 3))
            .append(", \"total\": ")
            .append(AutotestJson.fixed(metrics.totalMs, 3))
            .append("},\n");
        out.append(AutotestJson.indent(1))
            .append("\"memory_used_mb\": ")
            .append(metrics.memoryUsedMb)
            .append(",\n");
        out.append(AutotestJson.indent(1))
            .append("\"memory_max_mb\": ")
            .append(metrics.memoryMaxMb)
            .append(",\n");
        out.append(AutotestJson.indent(1))
            .append("\"total_columns\": ")
            .append(metrics.totalColumns)
            .append(",\n");
        out.append(AutotestJson.indent(1))
            .append("\"biome_count_present\": ")
            .append(metrics.biomeCountPresent)
            .append(",\n");
        out.append(AutotestJson.indent(1))
            .append("\"biome_count_candidates\": ")
            .append(metrics.biomeCountCandidates)
            .append(",\n");
        appendMapInt(out, 1, "biome_counts", metrics.biomeCounts, true);
        out.append(AutotestJson.indent(1))
            .append("\"biome_share\": {");
        int countIndex = 0;
        int total = Math.max(1, metrics.totalColumns);
        for (Map.Entry<String, Integer> entry : metrics.biomeCounts.entrySet()) {
            if (countIndex++ > 0) {
                out.append(",");
            }
            out.append("\n")
                .append(AutotestJson.indent(2))
                .append(AutotestJson.quote(entry.getKey()))
                .append(": ")
                .append(
                    AutotestJson.fixed(
                        entry.getValue()
                            .intValue() / (double) total,
                        6));
        }
        if (!metrics.biomeCounts.isEmpty()) {
            out.append("\n")
                .append(AutotestJson.indent(1));
        }
        out.append("},\n");
        out.append(AutotestJson.indent(1))
            .append("\"ocean_on_land\": ")
            .append(metrics.oceanOnLand)
            .append(",\n");
        appendMapInt(out, 1, "ocean_on_land_by_biome", metrics.oceanOnLandByBiome, true);
        appendStringArray(out, 1, "ocean_on_land_samples", metrics.oceanOnLandSamples, true);
        out.append(AutotestJson.indent(1))
            .append("\"land_in_water\": ")
            .append(metrics.landInWater)
            .append(",\n");
        appendMapInt(out, 1, "land_in_water_by_biome", metrics.landInWaterByBiome, true);
        appendStringArray(out, 1, "land_in_water_samples", metrics.landInWaterSamples, true);
        out.append(AutotestJson.indent(1))
            .append("\"profile_mismatch\": ")
            .append(metrics.profileMismatch)
            .append(",\n");
        out.append(AutotestJson.indent(1))
            .append("\"forbidden_adjacency\": ")
            .append(metrics.forbiddenAdjacency)
            .append(",\n");
        appendStringArray(out, 1, "forbidden_adjacency_samples", metrics.forbiddenSamples, true);
        appendHeightStats(out, 1, "height_jump_at_borders", metrics.heightStats, true, metrics);
        appendHeightStats(out, 1, "chunk_boundary_height_jump", metrics.chunkBoundaryHeightStats, true, null);
        out.append(AutotestJson.indent(1))
            .append("\"spawn_biome\": ")
            .append(AutotestJson.quote(metrics.spawnBiome))
            .append(",\n");
        String role = spawnRole(world, spawnX, spawnZ, env);
        int spawnHeight = world.getHeightValue(spawnX, spawnZ);
        out.append(AutotestJson.indent(1))
            .append("\"spawn_role\": ")
            .append(AutotestJson.quote(role))
            .append(",\n");
        out.append(AutotestJson.indent(1))
            .append("\"spawn_x\": ")
            .append(spawnX)
            .append(",\n");
        out.append(AutotestJson.indent(1))
            .append("\"spawn_z\": ")
            .append(spawnZ)
            .append(",\n");
        out.append(AutotestJson.indent(1))
            .append("\"spawn_height\": ")
            .append(spawnHeight)
            .append(",\n");
        boolean suitable = !isWaterRole(role) && spawnHeight >= 63;
        out.append(AutotestJson.indent(1))
            .append("\"spawn_suitable\": ")
            .append(suitable)
            .append(",\n");
        out.append(AutotestJson.indent(1))
            .append("\"determinism_hash\": ")
            .append(AutotestJson.quote(metrics.determinismHash))
            .append(",\n");
        appendMapString(out, 1, "chunk_hashes", metrics.chunkHashes, true);
        appendMapString(out, 1, "chunk_biome_hashes", metrics.chunkBiomeHashes, true);
        appendStringArray(out, 1, "unknown_biomes", unknownLabels(metrics), true);
        List<String> allExceptions = new ArrayList<String>(generation.exceptions);
        appendStringArray(out, 1, "exceptions", allExceptions, true);
        if (sampleDimensions) {
            out.append(AutotestJson.indent(1))
                .append("\"dimensions\": {\n");
            Integer[] ids = DimensionManager.getIDs();
            List<Integer> sortedIds = new ArrayList<Integer>();
            if (ids != null) {
                for (Integer id : ids) {
                    if (id != null && id.intValue() != 0) {
                        sortedIds.add(id);
                    }
                }
            }
            Collections.sort(sortedIds);
            int emitted = 0;
            for (Integer id : sortedIds) {
                WorldServer dimensionWorld = DimensionManager.getWorld(id.intValue());
                if (dimensionWorld == null) {
                    continue;
                }
                if (emitted++ > 0) {
                    out.append(",\n");
                }
                out.append(AutotestJson.indent(2))
                    .append(AutotestJson.quote(String.valueOf(id)))
                    .append(": ");
                appendDimensionSummary(out, dimensionWorld);
            }
            if (emitted > 0) {
                out.append("\n");
            }
            out.append(AutotestJson.indent(1))
                .append("},\n");
        } else {
            out.append(AutotestJson.indent(1))
                .append("\"dimensions\": {},\n");
        }
        out.append(AutotestJson.indent(1))
            .append("\"wall_time_ms\": ")
            .append(System.currentTimeMillis())
            .append("\n");
        out.append("}\n");
        return out.toString();
    }

    private static List<String> unknownLabels(Metrics metrics) {
        List<String> labels = new ArrayList<String>();
        for (Map.Entry<String, Integer> entry : metrics.unknownBiomes.entrySet()) {
            labels.add(entry.getKey() + " count=" + entry.getValue());
        }
        return labels;
    }

    private static void appendDimensionSummary(StringBuilder out, WorldServer world) {
        int dimensionId = world.provider == null ? Integer.MIN_VALUE : world.provider.dimensionId;
        Set<Long> keys = new LinkedHashSet<Long>();
        keys.add(chunkKey(0, 0));
        GenerationResult generation = generateChunks(world, keys);
        Map<String, Integer> counts = new TreeMap<String, Integer>();
        long hash = 0xcbf29ce484222325L;
        WorldChunkManager manager = world.getWorldChunkManager();
        for (Long boxed : generation.chunks.keySet()) {
            Chunk chunk = generation.chunks.get(boxed);
            for (int lz = 0; lz < 16; lz++) {
                for (int lx = 0; lx < 16; lx++) {
                    BiomeGenBase biome = chunk.getBiomeGenForWorldCoords(lx, lz, manager);
                    String label = label(biome);
                    Integer old = counts.get(label);
                    counts.put(label, Integer.valueOf(old == null ? 1 : old.intValue() + 1));
                    hash = mixLong(hash, biome == null ? -1 : biome.biomeID);
                    hash = mixLong(hash, chunk.getHeightValue(lx, lz));
                }
            }
        }
        out.append("{\"dimension\": ")
            .append(dimensionId)
            .append(", \"chunks_generated\": ")
            .append(generation.chunks.size())
            .append(", \"biome_counts\": ");
        appendInlineMapInt(out, counts);
        out.append(", \"determinism_hash\": ")
            .append(AutotestJson.quote(Long.toHexString(hash)))
            .append(", \"exceptions\": ");
        appendInlineStringArray(out, generation.exceptions);
        out.append("}");
    }

    private static void fieldString(StringBuilder out, int level, String name, String value, boolean comma) {
        out.append(AutotestJson.indent(level))
            .append(AutotestJson.quote(name))
            .append(": ")
            .append(AutotestJson.quote(value == null ? "" : value))
            .append(comma ? ",\n" : "\n");
    }

    private static void appendInlineMapInt(StringBuilder out, Map<String, Integer> map) {
        out.append("{");
        int i = 0;
        for (Map.Entry<String, Integer> entry : map.entrySet()) {
            if (i++ > 0) {
                out.append(", ");
            }
            out.append(AutotestJson.quote(entry.getKey()))
                .append(": ")
                .append(entry.getValue());
        }
        out.append("}");
    }

    private static void appendInlineStringArray(StringBuilder out, List<String> values) {
        out.append("[");
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                out.append(", ");
            }
            out.append(AutotestJson.quote(values.get(i)));
        }
        out.append("]");
    }

    private static void appendMapInt(StringBuilder out, int level, String name, Map<String, Integer> map,
        boolean comma) {
        out.append(AutotestJson.indent(level))
            .append(AutotestJson.quote(name))
            .append(": {\n");
        int i = 0;
        for (Map.Entry<String, Integer> entry : map.entrySet()) {
            out.append(AutotestJson.indent(level + 1))
                .append(AutotestJson.quote(entry.getKey()))
                .append(": ")
                .append(entry.getValue())
                .append(++i < map.size() ? ",\n" : "\n");
        }
        out.append(AutotestJson.indent(level))
            .append("}")
            .append(comma ? ",\n" : "\n");
    }

    private static void appendMapString(StringBuilder out, int level, String name, Map<String, String> map,
        boolean comma) {
        out.append(AutotestJson.indent(level))
            .append(AutotestJson.quote(name))
            .append(": {\n");
        int i = 0;
        for (Map.Entry<String, String> entry : map.entrySet()) {
            out.append(AutotestJson.indent(level + 1))
                .append(AutotestJson.quote(entry.getKey()))
                .append(": ")
                .append(AutotestJson.quote(entry.getValue()))
                .append(++i < map.size() ? ",\n" : "\n");
        }
        out.append(AutotestJson.indent(level))
            .append("}")
            .append(comma ? ",\n" : "\n");
    }

    private static void appendStringArray(StringBuilder out, int level, String name, List<String> values,
        boolean comma) {
        out.append(AutotestJson.indent(level))
            .append(AutotestJson.quote(name))
            .append(": [");
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                out.append(", ");
            }
            out.append(AutotestJson.quote(values.get(i)));
        }
        out.append("]")
            .append(comma ? ",\n" : "\n");
    }

    private static void appendHeightStats(StringBuilder out, int level, String name, HeightStats stats, boolean comma,
        Metrics ownerMetrics) {
        out.append(AutotestJson.indent(level))
            .append(AutotestJson.quote(name))
            .append(": {\n");
        out.append(AutotestJson.indent(level + 1))
            .append("\"edges\": ")
            .append(stats.edges)
            .append(",\n");
        out.append(AutotestJson.indent(level + 1))
            .append("\"gt8\": ")
            .append(stats.gt8)
            .append(",\n");
        out.append(AutotestJson.indent(level + 1))
            .append("\"gt16\": ")
            .append(stats.gt16)
            .append(",\n");
        out.append(AutotestJson.indent(level + 1))
            .append("\"gt24\": ")
            .append(stats.gt24)
            .append(",\n");
        out.append(AutotestJson.indent(level + 1))
            .append("\"mean\": ")
            .append(AutotestJson.fixed(stats.mean(), 3))
            .append(",\n");
        out.append(AutotestJson.indent(level + 1))
            .append("\"p95\": ")
            .append(stats.percentile(0.95D))
            .append(",\n");
        out.append(AutotestJson.indent(level + 1))
            .append("\"max\": ")
            .append(stats.max)
            .append(",\n");
        out.append(AutotestJson.indent(level + 1))
            .append("\"buckets\": ");
        appendInlineMapInt(out, stats.buckets);
        if (ownerMetrics != null) {
            out.append(",\n");
            out.append(AutotestJson.indent(level + 1))
                .append("\"by_terrain_class\": {\n");
            int i = 0;
            for (Map.Entry<String, HeightStats> entry : ownerMetrics.heightStatsByClassPair.entrySet()) {
                HeightStats pair = entry.getValue();
                out.append(AutotestJson.indent(level + 2))
                    .append(AutotestJson.quote(entry.getKey()))
                    .append(": {\"edges\": ")
                    .append(pair.edges)
                    .append(", \"gt8\": ")
                    .append(pair.gt8)
                    .append(", \"gt16\": ")
                    .append(pair.gt16)
                    .append(", \"gt24\": ")
                    .append(pair.gt24)
                    .append(", \"mean\": ")
                    .append(AutotestJson.fixed(pair.mean(), 3))
                    .append(", \"p95\": ")
                    .append(pair.percentile(0.95D))
                    .append(", \"max\": ")
                    .append(pair.max)
                    .append(", \"buckets\": ");
                appendInlineMapInt(out, pair.buckets);
                out.append("}")
                    .append(++i < ownerMetrics.heightStatsByClassPair.size() ? ",\n" : "\n");
            }
            out.append(AutotestJson.indent(level + 1))
                .append("}\n");
        } else {
            out.append("\n");
        }
        out.append(AutotestJson.indent(level))
            .append("}")
            .append(comma ? ",\n" : "\n");
    }

    private void writeFailureAudit(String fatal) {
        if (!reportDir.isDirectory()) {
            reportDir.mkdirs();
        }
        StringBuilder out = new StringBuilder();
        out.append("{\n");
        fieldString(out, 1, "mode", "UNKNOWN", true);
        fieldString(out, 1, "reason", "autotest-fatal", true);
        out.append(AutotestJson.indent(1))
            .append("\"exceptions\": [")
            .append(AutotestJson.quote(fatal == null ? "" : fatal))
            .append("]\n");
        out.append("}\n");
        try {
            writeText(new File(reportDir, "audit.json"), out.toString());
        } catch (Throwable ignored) {}
        try {
            writeText(new File(reportDir, "catalog.json"), "{\"mode\": \"UNKNOWN\", \"biomes\": []}\n");
        } catch (Throwable ignored) {}
    }

    private void writeDoneMarker(int code, String fatal) throws Exception {
        if (!reportDir.isDirectory()) {
            reportDir.mkdirs();
        }
        String content = String.valueOf(code) + (fatal == null ? "\n" : "\n" + fatal + "\n");
        writeText(new File(reportDir, "done.marker"), content);
    }

    private static void writeText(File file, String content) throws Exception {
        File parent = file.getParentFile();
        if (parent != null && !parent.isDirectory()) {
            parent.mkdirs();
        }
        FileOutputStream stream = new FileOutputStream(file);
        OutputStreamWriter writer = new OutputStreamWriter(stream, UTF_8);
        try {
            writer.write(content);
            writer.flush();
        } finally {
            writer.close();
            stream.close();
        }
    }

    private static String stackTrace(Throwable throwable) {
        StringWriter stringWriter = new StringWriter();
        PrintWriter writer = new PrintWriter(stringWriter);
        throwable.printStackTrace(writer);
        writer.flush();
        return stringWriter.toString();
    }

    /** Fallback environment used when the probe runs without WCC (for example inside a probe-only test jar). */
    private static final class BaselineEnvironment implements AutotestEnvironment {

        @Override
        public String mode() {
            return "VANILLA";
        }

        @Override
        public String reason() {
            return "no-wcc";
        }

        @Override
        public String adapterId() {
            return "none";
        }

        @Override
        public String catalogHash() {
            return "";
        }

        @Override
        public String terrainClass(BiomeGenBase biome) {
            return fallbackTerrainClass(biome);
        }

        @Override
        public String role(BiomeGenBase biome) {
            return fallbackRole(biome);
        }

        @Override
        public String provenance(BiomeGenBase biome) {
            return "NONE";
        }

        @Override
        public boolean isAccepted(BiomeGenBase biome) {
            return true;
        }

        @Override
        public int candidateCount() {
            int count = 0;
            BiomeGenBase[] array = BiomeGenBase.getBiomeGenArray();
            if (array != null) {
                for (BiomeGenBase biome : array) {
                    if (biome != null) {
                        count++;
                    }
                }
            }
            return count;
        }

        @Override
        public String catalogJson(String worldTypeId) {
            StringBuilder out = new StringBuilder(4096);
            out.append("{\n");
            fieldString(out, 1, "mode", "VANILLA", true);
            fieldString(out, 1, "reason", "no-wcc", true);
            fieldString(out, 1, "world_type", worldTypeId, true);
            out.append(AutotestJson.indent(1))
                .append("\"biomes\": [\n");
            BiomeGenBase[] array = BiomeGenBase.getBiomeGenArray();
            int emitted = 0;
            if (array != null) {
                for (BiomeGenBase biome : array) {
                    if (biome == null) {
                        continue;
                    }
                    if (emitted++ > 0) {
                        out.append(",\n");
                    }
                    out.append(AutotestJson.indent(2))
                        .append("{\"id\": ")
                        .append(biome.biomeID)
                        .append(", \"name\": ")
                        .append(AutotestJson.quote(biome.biomeName))
                        .append(", \"provenance\": \"NONE\", \"accepted\": true, \"enabled\": true}");
                }
            }
            if (emitted > 0) {
                out.append("\n");
            }
            out.append(AutotestJson.indent(1))
                .append("]\n")
                .append("}\n");
            return out.toString();
        }
    }
}
