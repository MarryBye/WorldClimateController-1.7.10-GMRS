package com.marrybye.worldclimatecontroller.common.autotest;

import java.util.Locale;
import java.util.Map;

import net.minecraft.world.World;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraftforge.common.DimensionManager;

import com.marrybye.worldclimatecontroller.Config;
import com.marrybye.worldclimatecontroller.catalog.BiomeCatalog;
import com.marrybye.worldclimatecontroller.catalog.BiomeDescriptor;
import com.marrybye.worldclimatecontroller.catalog.CatalogStats;
import com.marrybye.worldclimatecontroller.common.world.RuntimeFactory;
import com.marrybye.worldclimatecontroller.common.world.WccWorldRuntime;
import com.marrybye.worldclimatecontroller.common.world.WorldRuntimeRegistry;
import com.marrybye.worldclimatecontroller.common.world.WorldSyncInfo;

/** Connects the generic dependency-free autotest probe to WCC's runtime catalog and world mode data. */
public final class WccAutotestBridge implements AutotestEnvironment {

    private final World world;
    private final WccWorldRuntime runtime;
    private final BiomeCatalog catalog;

    private WccAutotestBridge(World world, WccWorldRuntime runtime, BiomeCatalog catalog) {
        this.world = world;
        this.runtime = runtime;
        this.catalog = catalog;
    }

    public static AutotestEnvironment create() {
        World world = DimensionManager.getWorld(0);
        WccWorldRuntime runtime = WorldRuntimeRegistry.get(world);
        BiomeCatalog catalog = runtime != null ? runtime.getCatalog() : null;
        if (catalog == null) {
            try {
                catalog = RuntimeFactory.buildCatalog(Config.getConfigDir());
            } catch (Throwable ignored) {
                catalog = BiomeCatalog.empty();
            }
        }
        return new WccAutotestBridge(world, runtime, catalog);
    }

    private WorldSyncInfo info() {
        return runtime == null ? null : runtime.getSyncInfo();
    }

    @Override
    public String mode() {
        WorldSyncInfo info = info();
        return info == null ? "UNKNOWN"
            : info.getMode()
                .name();
    }

    @Override
    public String reason() {
        WorldSyncInfo info = info();
        return info == null ? "runtime-unavailable" : info.getReason();
    }

    @Override
    public String adapterId() {
        return runtime == null || runtime.getAdapter() == null ? "none"
            : runtime.getAdapter()
                .getId();
    }

    @Override
    public String catalogHash() {
        return catalog == null ? "" : catalog.getHash();
    }

    @Override
    public String terrainClass(BiomeGenBase biome) {
        BiomeDescriptor descriptor = descriptor(biome);
        return descriptor == null ? null
            : descriptor.getTerrainClass()
                .name();
    }

    @Override
    public String role(BiomeGenBase biome) {
        BiomeDescriptor descriptor = descriptor(biome);
        return descriptor == null ? null
            : descriptor.getPrimaryRole()
                .name();
    }

    @Override
    public String provenance(BiomeGenBase biome) {
        BiomeDescriptor descriptor = descriptor(biome);
        return descriptor == null ? null
            : descriptor.getProvenance()
                .name();
    }

    @Override
    public boolean isAccepted(BiomeGenBase biome) {
        BiomeDescriptor descriptor = descriptor(biome);
        return descriptor != null && descriptor.isEnabled();
    }

    @Override
    public int candidateCount() {
        return catalog == null ? 0
            : catalog.getStats()
                .getAccepted();
    }

    private BiomeDescriptor descriptor(BiomeGenBase biome) {
        return catalog == null || biome == null ? null : catalog.getDescriptor(biome);
    }

    @Override
    public String catalogJson(String worldTypeId) {
        WorldSyncInfo info = info();
        CatalogStats stats = catalog == null ? null : catalog.getStats();
        StringBuilder out = new StringBuilder(16384);
        out.append("{\n");
        appendString(out, 1, "mode", mode(), true);
        appendString(out, 1, "reason", reason(), true);
        appendString(out, 1, "adapter", adapterId(), true);
        appendString(out, 1, "world_type", worldTypeId, true);
        appendString(out, 1, "catalog_hash", catalogHash(), true);
        if (info != null) {
            out.append(AutotestJson.indent(1))
                .append("\"algorithmVersion\": ")
                .append(info.getAlgorithmVersion())
                .append(",\n");
            out.append(AutotestJson.indent(1))
                .append("\"climateVariation\": ")
                .append(info.getClimateVariation())
                .append(",\n");
            out.append(AutotestJson.indent(1))
                .append("\"biomeRegionSize\": ")
                .append(info.getBiomeRegionSize())
                .append(",\n");
            appendString(out, 1, "world_type_saved", info.getWorldTypeId(), true);
        }
        if (stats != null) {
            out.append(AutotestJson.indent(1))
                .append("\"catalogRegistered\": ")
                .append(stats.getRegisteredBiomes())
                .append(",\n");
            out.append(AutotestJson.indent(1))
                .append("\"catalogAccepted\": ")
                .append(stats.getAccepted())
                .append(",\n");
            out.append(AutotestJson.indent(1))
                .append("\"catalogNonOverworld\": ")
                .append(stats.getNonOverworld())
                .append(",\n");
            out.append(AutotestJson.indent(1))
                .append("\"jsonApplied\": ")
                .append(stats.getJsonApplied())
                .append(",\n");
            out.append(AutotestJson.indent(1))
                .append("\"jsonUnmatched\": ")
                .append(stats.getJsonUnmatched())
                .append(",\n");
            out.append(AutotestJson.indent(1))
                .append("\"catalogReplacedLower\": ")
                .append(stats.getReplacedLowerProvenance())
                .append(",\n");
            out.append(AutotestJson.indent(1))
                .append("\"catalogAcceptedByProvenance\": {");
            int i = 0;
            for (Map.Entry<com.marrybye.worldclimatecontroller.catalog.DescriptorProvenance, Integer> entry : stats
                .getAcceptedByProvenance()
                .entrySet()) {
                if (i++ > 0) {
                    out.append(", ");
                }
                out.append(
                    AutotestJson.quote(
                        entry.getKey()
                            .name()))
                    .append(": ")
                    .append(entry.getValue());
            }
            out.append("},\n");
            appendInlineMap(out, 1, "catalogRejectedByReason", stats.getRejectedByReason(), true);
            appendStringArray(out, 1, "missing_descriptors", stats.getMissingDescriptors(), true);
            appendStringArray(out, 1, "disabled_descriptors", stats.getDisabledDescriptors(), true);
            appendStringArray(out, 1, "catalog_warnings", stats.getWarnings(), true);
        }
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
                BiomeDescriptor descriptor = descriptor(biome);
                boolean accepted = descriptor != null && descriptor.isEnabled();
                out.append(AutotestJson.indent(2))
                    .append("{\"id\": ")
                    .append(biome.biomeID)
                    .append(", \"name\": ")
                    .append(AutotestJson.quote(biome.biomeName))
                    .append(", \"key\": ")
                    .append(AutotestJson.quote(descriptor == null ? "" : descriptor.getKey()))
                    .append(", \"owner\": ")
                    .append(AutotestJson.quote(descriptor == null ? "" : descriptor.getOwner()))
                    .append(", \"provenance\": ")
                    .append(
                        AutotestJson.quote(
                            descriptor == null ? "NONE"
                                : descriptor.getProvenance()
                                    .name()))
                    .append(", \"confidence\": ")
                    .append(
                        AutotestJson.quote(
                            descriptor == null ? "NONE"
                                : descriptor.getConfidence()
                                    .name()))
                    .append(", \"accepted\": ")
                    .append(accepted)
                    .append(", \"enabled\": ")
                    .append(descriptor != null && descriptor.isEnabled());
                if (descriptor != null) {
                    out.append(", \"roles\": ")
                        .append(
                            AutotestJson.quote(
                                descriptor.getRoles()
                                    .toString()))
                        .append(", \"terrainClass\": ")
                        .append(
                            AutotestJson.quote(
                                descriptor.getTerrainClass()
                                    .name()))
                        .append(", \"weight\": ")
                        .append(AutotestJson.fixed(descriptor.getWeight(), 4))
                        .append(", \"rare\": ")
                        .append(descriptor.isRare())
                        .append(", \"temperatureBands\": [")
                        .append(descriptor.getMinTemperatureBand())
                        .append(", ")
                        .append(descriptor.getMaxTemperatureBand())
                        .append("]")
                        .append(", \"humidity\": [")
                        .append(AutotestJson.fixed(descriptor.getMinHumidity(), 3))
                        .append(", ")
                        .append(AutotestJson.fixed(descriptor.getMaxHumidity(), 3))
                        .append("]")
                        .append(", \"temperatureRange\": [")
                        .append(AutotestJson.fixed(descriptor.getMinTemperature(), 3))
                        .append(", ")
                        .append(AutotestJson.fixed(descriptor.getMaxTemperature(), 3))
                        .append("]")
                        .append(", \"availableForWorldType\": ")
                        .append(descriptor.availableFor(worldTypeId));
                }
                out.append("}");
            }
        }
        if (emitted > 0) {
            out.append("\n");
        }
        out.append(AutotestJson.indent(1))
            .append("]\n");
        out.append("}\n");
        return out.toString();
    }

    private static void appendString(StringBuilder out, int level, String name, String value, boolean comma) {
        out.append(AutotestJson.indent(level))
            .append(AutotestJson.quote(name))
            .append(": ")
            .append(AutotestJson.quote(value == null ? "" : value))
            .append(comma ? ",\n" : "\n");
    }

    private static void appendInlineMap(StringBuilder out, int level, String name, Map<String, Integer> map,
        boolean comma) {
        out.append(AutotestJson.indent(level))
            .append(AutotestJson.quote(name))
            .append(": {");
        int i = 0;
        for (Map.Entry<String, Integer> entry : map.entrySet()) {
            if (i++ > 0) {
                out.append(", ");
            }
            out.append(AutotestJson.quote(entry.getKey()))
                .append(": ")
                .append(entry.getValue());
        }
        out.append("}")
            .append(comma ? ",\n" : "\n");
    }

    private static void appendStringArray(StringBuilder out, int level, String name, java.util.List<String> values,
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

    static String lower(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT);
    }
}
