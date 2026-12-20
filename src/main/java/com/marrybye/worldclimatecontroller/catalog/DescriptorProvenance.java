package com.marrybye.worldclimatecontroller.catalog;

/** Where a biome descriptor came from. Higher ordinal in this list wins conflicts (except JSON overrides). */
public enum DescriptorProvenance {

    AUTO(0),
    BRIDGE(1),
    API(2),
    JSON(3);

    private final int priority;

    DescriptorProvenance(int priority) {
        this.priority = priority;
    }

    public int getPriority() {
        return priority;
    }
}
