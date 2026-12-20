package com.marrybye.worldclimatecontroller.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import net.minecraft.world.biome.BiomeGenBase;

import com.marrybye.worldclimatecontroller.Config;
import com.marrybye.worldclimatecontroller.catalog.BiomeDescriptor;
import com.marrybye.worldclimatecontroller.catalog.BiomeRegistry;

/**
 * Client-side resolver for declarative WCC biome tints registered through the API/IMC. Only descriptor overrides are
 * supplied; undeclared channels keep the biome's own color. Forge's BiomeEvent color hooks are used instead of mixins.
 */
public final class BiomeColorService {

    public static final int TYPE_GRASS = 0;
    public static final int TYPE_FOLIAGE = 1;
    public static final int TYPE_WATER = 2;

    private static final Object TABLE_LOCK = new Object();
    private static volatile ColorTable TABLE;

    private BiomeColorService() {}

    private static final class ColorTable {

        final long version;
        final int[][] colors = new int[3][256];

        ColorTable(long version) {
            this.version = version;
            for (int type = 0; type < 3; type++) {
                for (int id = 0; id < 256; id++) {
                    colors[type][id] = -1;
                }
            }
        }

        int color(int type, int biomeId) {
            if (biomeId < 0 || biomeId >= 256) {
                return -1;
            }
            return colors[type][biomeId];
        }
    }

    private static ColorTable table() {
        ColorTable current = TABLE;
        long version = BiomeRegistry.getVersion();
        if (current != null && current.version == version) {
            return current;
        }
        synchronized (TABLE_LOCK) {
            current = TABLE;
            if (current == null || current.version != version) {
                current = buildTable(version);
                TABLE = current;
            }
            return current;
        }
    }

    private static ColorTable buildTable(long version) {
        ColorTable table = new ColorTable(version);
        List<BiomeDescriptor> sorted = new ArrayList<BiomeDescriptor>(BiomeRegistry.descriptors());
        Collections.sort(sorted, new Comparator<BiomeDescriptor>() {

            @Override
            public int compare(BiomeDescriptor left, BiomeDescriptor right) {
                return left.getStableKey()
                    .compareTo(right.getStableKey());
            }
        });
        for (BiomeDescriptor descriptor : sorted) {
            if (descriptor == null || descriptor.getBiome() == null) {
                continue;
            }
            int id = descriptor.getBiome().biomeID;
            if (id < 0 || id >= 256) {
                continue;
            }
            put(table, TYPE_GRASS, id, descriptor.getGrassColor());
            put(table, TYPE_FOLIAGE, id, descriptor.getFoliageColor());
            put(table, TYPE_WATER, id, descriptor.getWaterColor());
        }
        return table;
    }

    private static void put(ColorTable table, int type, int id, int color) {
        if (color >= 0 && table.colors[type][id] < 0) {
            table.colors[type][id] = color & 0xFFFFFF;
        }
    }

    /** Explicit WCC color for a biome channel, or -1 when the biome keeps its native color. */
    public static int descriptorColor(int type, BiomeGenBase biome) {
        if (biome == null || !Config.biomeTintsEnabled) {
            return -1;
        }
        return table().color(type, biome.biomeID);
    }
}
