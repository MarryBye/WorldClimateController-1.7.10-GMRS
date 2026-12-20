package com.marrybye.worldclimatecontroller.catalog;

import java.util.List;

/** One link in the descriptor source chain (explicit API, compat bridge, auto descriptors). */
public interface DescriptorSource {

    String getName();

    DescriptorProvenance getProvenance();

    /** Returns the descriptors contributed by this source for the current Forge biome registry. */
    List<BiomeDescriptor> collect();
}
