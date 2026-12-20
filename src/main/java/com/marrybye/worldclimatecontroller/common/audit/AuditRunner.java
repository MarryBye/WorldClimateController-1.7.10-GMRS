package com.marrybye.worldclimatecontroller.common.audit;

import java.util.IdentityHashMap;

import net.minecraft.world.WorldType;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraft.world.gen.layer.GenLayer;
import net.minecraft.world.gen.layer.IntCache;

import com.marrybye.worldclimatecontroller.catalog.BiomeCatalog;
import com.marrybye.worldclimatecontroller.catalog.BiomeDescriptor;
import com.marrybye.worldclimatecontroller.catalog.BiomeRole;
import com.marrybye.worldclimatecontroller.catalog.BiomeRoles;
import com.marrybye.worldclimatecontroller.catalog.BiomeSelector;
import com.marrybye.worldclimatecontroller.catalog.CatalogStats;
import com.marrybye.worldclimatecontroller.catalog.DescriptorProvenance;
import com.marrybye.worldclimatecontroller.catalog.GeneratorAdapter;
import com.marrybye.worldclimatecontroller.catalog.GeneratorMode;
import com.marrybye.worldclimatecontroller.catalog.SelectionMetrics;
import com.marrybye.worldclimatecontroller.catalog.TerrainClass;
import com.marrybye.worldclimatecontroller.common.gen.LayerBuilder;
import com.marrybye.worldclimatecontroller.core.ClimateMap;
import com.marrybye.worldclimatecontroller.core.ClimateParams;

/**
 * Generates a numerical compatibility audit for an area (default 20x20 chunks) by sampling the real raw and WCC
 * GenLayer stacks at quart resolution without generating or loading chunks. The same numbers can be compared to vanilla
 * baseline values produced from the raw stack.
 */
public final class AuditRunner {

    public static final int DEFAULT_AREA_CHUNKS = 20;
    private static final double HEIGHT_JUMP_THRESHOLD = 24.0D;

    private AuditRunner() {}

    public static AuditReport run(long seed, WorldType worldType, String worldTypeId, GeneratorMode mode,
        ClimateParams params, int biomeRegionSize, BiomeCatalog catalog, int areaChunks) {
        return run(seed, worldType, worldTypeId, mode, params, biomeRegionSize, catalog, areaChunks, 0, 0);
    }

    public static AuditReport run(long seed, WorldType worldType, String worldTypeId, GeneratorMode mode,
        ClimateParams params, int biomeRegionSize, BiomeCatalog catalog, int areaChunks, int centerBlockX,
        int centerBlockZ) {
        int chunks = Math.max(4, Math.min(64, areaChunks <= 0 ? DEFAULT_AREA_CHUNKS : areaChunks));
        WorldType type = worldType == null ? WorldType.DEFAULT : worldType;
        String typeId = worldTypeId == null ? "default" : worldTypeId;
        AuditReport.Builder report = new AuditReport.Builder();
        report.areaChunks = chunks;
        report.wrapMode = mode == GeneratorMode.WRAP;
        report.mode = mode == null ? "PASSIVE" : mode.name();
        report.seed = seed;
        report.worldTypeId = typeId;
        report.algorithmVersion = params.getAlgorithmVersion();
        report.climateVariation = params.getClimateVariation();
        report.biomeRegionSize = biomeRegionSize;
        report.catalogHash = catalog.getHash();

        CatalogStats stats = catalog.getStats();
        report.catalogRegistered = stats.getRegisteredBiomes();
        report.catalogAccepted = stats.getAccepted();
        for (DescriptorProvenance provenance : DescriptorProvenance.values()) {
            report.catalogAcceptedByProvenance.put(provenance.name(), Integer.valueOf(stats.getAccepted(provenance)));
        }
        report.catalogRejectedByReason.putAll(stats.getRejectedByReason());
        report.catalogJsonApplied = stats.getJsonApplied();
        report.catalogJsonUnmatched = stats.getJsonUnmatched();
        report.catalogDisabled = stats.getDisabledDescriptors()
            .size();
        report.catalogReplacedLower = stats.getReplacedLowerProvenance();
        report.missingDescriptors.addAll(stats.getMissingDescriptors());

        GeneratorAdapter adapter = com.marrybye.worldclimatecontroller.catalog.GeneratorAdapters.select(type, seed);
        report.adapterId = adapter == null ? "none" : adapter.getId();

        int quartSize = chunks * 4;
        int quartStartX = Math.floorDiv(centerBlockX, 4) - quartSize / 2;
        int quartStartZ = Math.floorDiv(centerBlockZ, 4) - quartSize / 2;
        report.columns = quartSize * quartSize;

        GenLayer rawLayer = null;
        GenLayer wccLayer = null;
        SelectionMetrics metrics = null;
        ClimateMap climateMap = null;
        try {
            LayerBuilder.BuiltLayers rawStack = LayerBuilder.buildStack(seed, type, GeneratorMode.PASSIVE, null, null);
            rawLayer = rawStack.getGenerationLayer();
            if (mode == GeneratorMode.WRAP && adapter != null) {
                climateMap = new ClimateMap(seed, 0, params);
                metrics = new SelectionMetrics();
                BiomeSelector selector = new BiomeSelector(catalog, adapter, biomeRegionSize);
                LayerBuilder.BuiltLayers wrapped = LayerBuilder
                    .buildWrapStack(seed, type, typeId, climateMap, catalog, selector, adapter, metrics);
                report.layerInjected = wrapped.isInjected();
                if (wrapped.isInjected() && !wrapped.isForeignDetected()) {
                    wccLayer = wrapped.getGenerationLayer();
                } else {
                    if (wrapped.isForeignDetected()) {
                        report.reason = "foreign-biome-source";
                    } else if (wrapped.getFailureReason() != null) {
                        report.reason = wrapped.getFailureReason();
                    }
                }
            }
            if (wccLayer == null) {
                wccLayer = rawLayer;
            }
            if (report.reason.isEmpty()) {
                report.reason = mode == GeneratorMode.WRAP ? "audit-wrap" : "audit-passive";
            }

            int[] rawIds = sampleLayer(rawLayer, quartStartX, quartStartZ, quartSize);
            int[] wccIds = wccLayer == rawLayer ? rawIds : sampleLayer(wccLayer, quartStartX, quartStartZ, quartSize);
            compareSamples(report, rawIds, wccIds, quartSize, catalog);
            if (metrics != null) {
                report.selected = metrics.getSelected();
                report.rareSelections = metrics.getRareSelections();
                report.terrainClassExpansions = metrics.getTerrainClassExpansions();
                report.climateRelaxations = metrics.getClimateRelaxations();
                report.vanillaFallbacks = metrics.getVanillaFallbacks();
                report.selectionByRole.putAll(metrics.getSelectedByRole());
            }
        } finally {
            if (climateMap != null) {
                climateMap.close();
            }
        }
        return new AuditReport(report);
    }

    private static int[] sampleLayer(GenLayer layer, int quartStartX, int quartStartZ, int quartSize) {
        IntCache.resetIntCache();
        int[] generated = layer.getInts(quartStartX, quartStartZ, quartSize, quartSize);
        int[] copy = generated.clone();
        IntCache.resetIntCache();
        return copy;
    }

    private static void compareSamples(AuditReport.Builder report, int[] rawIds, int[] wccIds, int quartSize,
        BiomeCatalog catalog) {
        IdentityHashMap<BiomeGenBase, Boolean> missingRaw = new IdentityHashMap<BiomeGenBase, Boolean>();
        IdentityHashMap<BiomeGenBase, Boolean> missingWcc = new IdentityHashMap<BiomeGenBase, Boolean>();
        BiomeGenBase[] rawBiomes = new BiomeGenBase[rawIds.length];
        BiomeGenBase[] wccBiomes = new BiomeGenBase[wccIds.length];
        BiomeRole[] rawRoles = new BiomeRole[rawIds.length];
        BiomeRole[] wccRoles = new BiomeRole[wccIds.length];
        TerrainClass[] rawClasses = new TerrainClass[rawIds.length];
        TerrainClass[] wccClasses = new TerrainClass[wccIds.length];
        for (int i = 0; i < rawIds.length; i++) {
            BiomeGenBase raw = BiomeGenBase.getBiome(rawIds[i]);
            BiomeGenBase wcc = BiomeGenBase.getBiome(wccIds[i]);
            rawBiomes[i] = raw;
            wccBiomes[i] = wcc;
            rawRoles[i] = BiomeRoles.roleForSource(raw, catalog);
            wccRoles[i] = BiomeRoles.roleForSource(wcc, catalog);
            rawClasses[i] = terrainClass(raw, rawRoles[i], catalog);
            wccClasses[i] = terrainClass(wcc, wccRoles[i], catalog);
            if (raw != null && catalog.getDescriptor(raw) == null) {
                missingRaw.put(raw, Boolean.TRUE);
            }
            if (wcc != null && catalog.getDescriptor(wcc) == null) {
                missingWcc.put(wcc, Boolean.TRUE);
            }
            if (rawRoles[i] == BiomeRole.LAND && (wccRoles[i] == BiomeRole.OCEAN || wccRoles[i] == BiomeRole.DEEP_OCEAN
                || wccRoles[i] == BiomeRole.RIVER)) {
                report.oceanOnLand++;
            }
            if ((rawRoles[i] == BiomeRole.OCEAN || rawRoles[i] == BiomeRole.DEEP_OCEAN
                || rawRoles[i] == BiomeRole.RIVER) && wccRoles[i] == BiomeRole.LAND) {
                report.landInWater++;
            }
            if (rawClasses[i] != wccClasses[i]) {
                report.classMismatchColumns++;
            }
        }
        for (BiomeGenBase biome : missingRaw.keySet()) {
            addMissing(report, biome, "raw");
        }
        for (BiomeGenBase biome : missingWcc.keySet()) {
            addMissing(report, biome, "wcc");
        }
        for (int z = 0; z < quartSize; z++) {
            for (int x = 0; x < quartSize; x++) {
                int i = x + z * quartSize;
                if (x + 1 < quartSize) {
                    int j = i + 1;
                    updateBorder(report, rawClasses[i], rawClasses[j], wccClasses[i], wccClasses[j]);
                }
                if (z + 1 < quartSize) {
                    int j = i + quartSize;
                    updateBorder(report, rawClasses[i], rawClasses[j], wccClasses[i], wccClasses[j]);
                }
            }
        }
    }

    private static void addMissing(AuditReport.Builder report, BiomeGenBase biome, String side) {
        if (biome == null) {
            return;
        }
        String label = (biome.biomeName == null ? "id:" + biome.biomeID : biome.biomeName + "#" + biome.biomeID) + " ["
            + side
            + "]";
        if (!report.missingDescriptors.contains(label)) {
            report.missingDescriptors.add(label);
        }
    }

    private static TerrainClass terrainClass(BiomeGenBase biome, BiomeRole role, BiomeCatalog catalog) {
        BiomeDescriptor descriptor = catalog == null || biome == null ? null : catalog.getDescriptor(biome);
        if (descriptor != null) {
            return descriptor.getTerrainClass();
        }
        return BiomeDescriptor.classifyTerrain(biome, role);
    }

    private static void updateBorder(AuditReport.Builder report, TerrainClass rawA, TerrainClass rawB,
        TerrainClass wccA, TerrainClass wccB) {
        if (rawA != rawB) {
            report.rawBorderClassChanges++;
        }
        if (wccA != wccB) {
            report.borderClassChanges++;
        }
        if (nominalHeightDifference(rawA, rawB) > HEIGHT_JUMP_THRESHOLD) {
            report.rawHeightJumpEdges++;
        }
        if (nominalHeightDifference(wccA, wccB) > HEIGHT_JUMP_THRESHOLD) {
            report.heightJumpEdges++;
        }
    }

    /** Nominal mid-height per class used for border jump statistics, not for world generation. */
    private static double nominalHeight(TerrainClass terrainClass) {
        switch (terrainClass) {
            case DEEP_OCEAN:
                return 32.0D;
            case OCEAN:
                return 52.0D;
            case SHORE:
                return 63.0D;
            case PLAINS:
                return 70.0D;
            case HILLS:
                return 92.0D;
            case MOUNTAINS:
                return 125.0D;
            default:
                return 70.0D;
        }
    }

    private static double nominalHeightDifference(TerrainClass first, TerrainClass second) {
        return Math.abs(nominalHeight(first) - nominalHeight(second));
    }
}
