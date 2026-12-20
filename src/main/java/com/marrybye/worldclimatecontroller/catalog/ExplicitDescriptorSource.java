package com.marrybye.worldclimatecontroller.catalog;

import java.util.List;

/** Descriptor source for explicit Java API and IMC registrations. */
public final class ExplicitDescriptorSource implements DescriptorSource {

    @Override
    public String getName() {
        return "api";
    }

    @Override
    public DescriptorProvenance getProvenance() {
        return DescriptorProvenance.API;
    }

    @Override
    public List<BiomeDescriptor> collect() {
        return BiomeRegistry.descriptors();
    }
}
