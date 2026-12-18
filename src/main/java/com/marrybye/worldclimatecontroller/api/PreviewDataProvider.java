package com.marrybye.worldclimatecontroller.api;

import net.minecraft.world.World;

/**
 * Optional adapter registered by a world type or terrain mod so WCC's shared preview screen can show its biomes,
 * heights and relief. WCC itself never references consumer mod classes; all data crosses this API.
 */
public interface PreviewDataProvider {

    String getId();

    /** True when {@code worldTypeName} belongs to this provider (for example RWG's world type). */
    boolean matchesWorldType(String worldTypeName);

    /**
     * Server-side context token sent with {@code /wcc_preview}, which lets the client recreate world-specific preview
     * options without WCC knowing them. Return an empty string when no options are needed.
     */
    String createServerContext(World world);

    PreviewDataSource createDataSource(PreviewRequest request);
}
