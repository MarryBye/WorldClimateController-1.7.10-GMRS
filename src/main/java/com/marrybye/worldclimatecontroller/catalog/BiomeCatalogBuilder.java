package com.marrybye.worldclimatecontroller.catalog;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;

import net.minecraft.world.biome.BiomeGenBase;

/**
 * Builds an immutable {@link BiomeCatalog} following the descriptor priority chain:
 * JSON override &gt; explicit API/IMC &gt; built-in vanilla and compat bridges &gt; auto descriptors.
 * Descriptors are collected lazily from the actual Forge biome registry at world creation/load time.
 */
public final class BiomeCatalogBuilder {

    private BiomeCatalogBuilder() {}

    public static BiomeCatalog build(File configDir, List<BiomeDescriptor> compatBridgeDescriptors) {
        CatalogStats.Builder stats = new CatalogStats.Builder();

        // Start with auto descriptors for every overworld biome currently present in Forge's biome array.
        AutoDescriptorSource autoSource = new AutoDescriptorSource();
        List<BiomeDescriptor> merged = new ArrayList<BiomeDescriptor>(
            mergeByBiome(Collections.<BiomeDescriptor>emptyList(), autoSource.collect(stats), stats));

        // Built-in vanilla bridge descriptors.
        merged = mergeByBiome(merged, VanillaDescriptors.build(), stats);

        // Built-in optional mod bridges (BOP, Thaumcraft, ...), created by soft compat modules.
        if (compatBridgeDescriptors != null && !compatBridgeDescriptors.isEmpty()) {
            merged = mergeByBiome(merged, compatBridgeDescriptors, stats);
        }

        // Explicit Java API / IMC declarations.
        merged = mergeByBiome(merged, new ExplicitDescriptorSource().collect(), stats);

        // User/modpack JSON overrides.
        merged = JsonOverrides.apply(merged, configDir, stats);

        List<BiomeDescriptor> accepted = new ArrayList<BiomeDescriptor>(merged.size());
        IdentityHashMap<BiomeGenBase, Boolean> acceptedBiomes = new IdentityHashMap<BiomeGenBase, Boolean>();
        for (BiomeDescriptor descriptor : merged) {
            if (descriptor == null || descriptor.getBiome() == null) {
                continue;
            }
            if (!descriptor.isEnabled()) {
                stats.disable(descriptor.getStableKey());
                continue;
            }
            accepted.add(descriptor);
            acceptedBiomes.put(descriptor.getBiome(), Boolean.TRUE);
            stats.accept(descriptor.getProvenance());
        }

        BiomeGenBase[] array = BiomeGenBase.getBiomeGenArray();
        if (array != null) {
            for (BiomeGenBase biome : array) {
                if (biome == null || AutoDescriptorSource.isNonOverworld(biome)) {
                    continue;
                }
                if (!acceptedBiomes.containsKey(biome)) {
                    stats.missing(biome.biomeName + "#" + biome.biomeID);
                }
            }
        }
        if (accepted.isEmpty()) {
            stats.warning("Catalog is empty: no enabled biome descriptors were built");
        }
        return new BiomeCatalog(accepted, stats.build());
    }

    private static List<BiomeDescriptor> mergeByBiome(List<BiomeDescriptor> base, List<BiomeDescriptor> additions,
        CatalogStats.Builder stats) {
        List<BiomeDescriptor> result = new ArrayList<BiomeDescriptor>(base);
        IdentityHashMap<BiomeGenBase, Integer> indexByBiome = new IdentityHashMap<BiomeGenBase, Integer>();
        for (int i = 0; i < result.size(); i++) {
            BiomeDescriptor descriptor = result.get(i);
            if (descriptor != null && descriptor.getBiome() != null) {
                indexByBiome.put(descriptor.getBiome(), Integer.valueOf(i));
            }
        }
        if (additions == null) {
            return result;
        }
        for (BiomeDescriptor candidate : additions) {
            if (candidate == null || candidate.getBiome() == null) {
                continue;
            }
            Integer existingIndex = indexByBiome.get(candidate.getBiome());
            if (existingIndex == null) {
                indexByBiome.put(candidate.getBiome(), Integer.valueOf(result.size()));
                result.add(candidate);
                continue;
            }
            BiomeDescriptor existing = result.get(existingIndex.intValue());
            int candidatePriority = candidate.getProvenance()
                .getPriority();
            int existingPriority = existing.getProvenance()
                .getPriority();
            if (candidatePriority > existingPriority) {
                result.set(existingIndex.intValue(), candidate);
                if (stats != null) {
                    stats.replacedLowerProvenance++;
                }
            } else if (candidatePriority == existingPriority) {
                // Same-priority explicit/compat re-registration replaces the earlier one.
                result.set(existingIndex.intValue(), candidate);
            } else if (stats != null) {
                stats.reject("lower-provenance-skipped");
            }
        }
        return result;
    }
}
