package com.marrybye.worldclimatecontroller.catalog;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.world.biome.BiomeGenBase;

/**
 * Built-in descriptors for vanilla 1.7.10 overworld biomes. They have BRIDGE provenance so explicit API registrations
 * and JSON overrides can replace them while auto descriptors remain the fallback for everything else.
 */
public final class VanillaDescriptors {

    public static final String OWNER = "minecraft";

    private VanillaDescriptors() {}

    public static List<BiomeDescriptor> build() {
        List<BiomeDescriptor> list = new ArrayList<BiomeDescriptor>();

        // Water roles.
        add(list, water(BiomeGenBase.ocean, BiomeRole.OCEAN, 1.0D, 1, 4));
        add(list, water(BiomeGenBase.deepOcean, BiomeRole.DEEP_OCEAN, 1.0D, 1, 4));
        add(list, water(BiomeGenBase.frozenOcean, BiomeRole.OCEAN, BiomeRole.DEEP_OCEAN, 1.0D, 0, 0));
        add(list, river(BiomeGenBase.river, 1.0D, 1, 4));
        add(list, river(BiomeGenBase.frozenRiver, 1.0D, 0, 0));

        // Coasts and beaches.
        add(list, coast(BiomeGenBase.beach, 1.0D, 2, 4));
        add(list, coast(BiomeGenBase.coldBeach, 1.0D, 0, 2));
        add(list, coast(BiomeGenBase.stoneBeach, 0.6D, 1, 3));

        // Frozen band.
        add(list, land(BiomeGenBase.icePlains, 1.0D, 0, 0));
        add(list, land(BiomeGenBase.iceMountains, 0.65D, 0, 0));
        add(list, land(BiomeGenBase.coldTaiga, 0.9D, 0, 0));
        add(list, land(BiomeGenBase.coldTaigaHills, 0.7D, 0, 0));

        // Cold band.
        add(list, land(BiomeGenBase.taiga, 1.0D, 1, 1));
        add(list, land(BiomeGenBase.taigaHills, 0.8D, 1, 1));
        add(list, land(BiomeGenBase.megaTaiga, 0.55D, 1, 1));
        add(list, land(BiomeGenBase.megaTaigaHills, 0.55D, 1, 1));
        add(list, land(BiomeGenBase.extremeHills, 0.85D, 1, 1));
        add(list, land(BiomeGenBase.extremeHillsPlus, 0.55D, 1, 1));
        add(list, land(BiomeGenBase.extremeHillsEdge, 0.45D, 1, 1));

        // Temperate band.
        add(list, land(BiomeGenBase.plains, 1.0D, 2, 2));
        add(list, land(BiomeGenBase.forest, 1.0D, 2, 2));
        add(list, land(BiomeGenBase.forestHills, 0.8D, 2, 2));
        add(list, land(BiomeGenBase.birchForest, 0.8D, 2, 2));
        add(list, land(BiomeGenBase.birchForestHills, 0.65D, 2, 2));
        add(
            list,
            land(BiomeGenBase.roofedForest, 0.55D, 2, 2).toBuilder()
                .humidity(-0.15D, 1.0D)
                .build());
        add(
            list,
            land(BiomeGenBase.swampland, 0.6D, 2, 2).toBuilder()
                .humidity(-0.05D, 1.0D)
                .build());

        // Warm band; jungle variants also reach the humid half of the hot band.
        add(
            list,
            land(BiomeGenBase.jungle, 1.0D, 3, 4).toBuilder()
                .humidity(-0.10D, 1.0D)
                .build());
        add(
            list,
            land(BiomeGenBase.jungleHills, 0.8D, 3, 4).toBuilder()
                .humidity(-0.10D, 1.0D)
                .build());
        add(
            list,
            land(BiomeGenBase.jungleEdge, 0.5D, 3, 3).toBuilder()
                .humidity(-0.15D, 1.0D)
                .build());
        add(list, land(BiomeGenBase.savanna, 0.8D, 3, 3));
        add(list, land(BiomeGenBase.savannaPlateau, 0.5D, 3, 3));

        // Hot dry biomes; humid hot columns select jungle variants above.
        add(
            list,
            land(BiomeGenBase.desert, 1.0D, 4, 4).toBuilder()
                .humidity(-1.0D, -0.05D)
                .build());
        add(
            list,
            land(BiomeGenBase.desertHills, 0.8D, 4, 4).toBuilder()
                .humidity(-1.0D, -0.05D)
                .build());
        add(
            list,
            land(BiomeGenBase.mesa, 0.7D, 4, 4).toBuilder()
                .humidity(-1.0D, 0.0D)
                .build());
        add(
            list,
            land(BiomeGenBase.mesaPlateau, 0.5D, 4, 4).toBuilder()
                .humidity(-1.0D, 0.0D)
                .build());
        add(
            list,
            land(BiomeGenBase.mesaPlateau_F, 0.5D, 4, 4).toBuilder()
                .humidity(-1.0D, 0.0D)
                .build());

        // Rare but valid island biomes.
        add(
            list,
            BiomeDescriptor.builder(BiomeGenBase.mushroomIsland, OWNER)
                .roles(BiomeRole.LAND)
                .temperatureBands(2, 4)
                .weight(0.05D)
                .rare(true)
                .placementScale(0.75D)
                .provenance(DescriptorProvenance.BRIDGE)
                .confidence(Confidence.HIGH)
                .build());
        add(
            list,
            coast(BiomeGenBase.mushroomIslandShore, 0.04D, 2, 4).toBuilder()
                .rare(true)
                .build());

        // Vanilla mutated variants (ids base+128) are emitted by GenLayerHills/GenLayerRareBiome after base selection.
        // Include descriptors so they are known to the catalog, audit and color service, but give them negligible
        // selection weight so WCC base selection never picks them directly.
        int baseCount = list.size();
        for (int i = 0; i < baseCount; i++) {
            BiomeDescriptor base = list.get(i);
            if (base == null || base.getBiome() == null) {
                continue;
            }
            int mutatedId = base.getBiome().biomeID + 128;
            if (mutatedId < 0 || mutatedId >= 256) {
                continue;
            }
            BiomeGenBase mutated = BiomeGenBase.getBiome(mutatedId);
            if (mutated == null || mutated == base.getBiome()) {
                continue;
            }
            list.add(
                BiomeDescriptor.builder(mutated, OWNER)
                    .key(BiomeDescriptor.canonicalKey(OWNER, mutated))
                    .roles(
                        base.getRoles()
                            .toArray(new BiomeRole[0]))
                    .temperatureBands(base.getMinTemperatureBand(), base.getMaxTemperatureBand())
                    .temperatureRange(base.getMinTemperature(), base.getMaxTemperature())
                    .humidity(base.getMinHumidity(), base.getMaxHumidity())
                    .terrainClass(base.getTerrainClass())
                    .priority(base.getPriority())
                    .weight(0.02D)
                    .placementScale(base.getPlacementScale())
                    .rare(true)
                    .provenance(DescriptorProvenance.BRIDGE)
                    .confidence(Confidence.HIGH)
                    .build());
        }
        return list;
    }

    private static void add(List<BiomeDescriptor> list, BiomeDescriptor descriptor) {
        if (descriptor != null && descriptor.getBiome() != null) {
            list.add(descriptor);
        }
    }

    private static BiomeDescriptor water(BiomeGenBase biome, BiomeRole role, double weight, int minBand, int maxBand) {
        if (biome == null) return null;
        return base(biome).roles(role)
            .temperatureBands(minBand, maxBand)
            .weight(weight)
            .build();
    }

    private static BiomeDescriptor water(BiomeGenBase biome, BiomeRole roleA, BiomeRole roleB, double weight,
        int minBand, int maxBand) {
        if (biome == null) return null;
        return base(biome).roles(roleA, roleB)
            .temperatureBands(minBand, maxBand)
            .weight(weight)
            .build();
    }

    private static BiomeDescriptor river(BiomeGenBase biome, double weight, int minBand, int maxBand) {
        if (biome == null) return null;
        return base(biome).roles(BiomeRole.RIVER)
            .temperatureBands(minBand, maxBand)
            .weight(weight)
            .build();
    }

    private static BiomeDescriptor coast(BiomeGenBase biome, double weight, int minBand, int maxBand) {
        if (biome == null) return null;
        return base(biome).roles(BiomeRole.COAST)
            .temperatureBands(minBand, maxBand)
            .weight(weight)
            .build();
    }

    private static BiomeDescriptor land(BiomeGenBase biome, double weight, int minBand, int maxBand) {
        if (biome == null) return null;
        return base(biome).roles(BiomeRole.LAND)
            .temperatureBands(minBand, maxBand)
            .weight(weight)
            .build();
    }

    private static BiomeDescriptor.Builder base(BiomeGenBase biome) {
        return BiomeDescriptor.builder(biome, OWNER)
            .key(BiomeDescriptor.canonicalKey(OWNER, biome))
            .provenance(DescriptorProvenance.BRIDGE)
            .confidence(Confidence.HIGH);
    }
}
