package com.marrybye.worldclimatecontroller.api;

import java.util.List;

/**
 * Optional extension of a {@link PreviewDataSource}: when implemented, WCC scans structure markers for the visible
 * chunk range on a background thread and overlays/describes them in the preview. Implementations should return an
 * empty list when structure scanning is unsupported or interrupted.
 */
public interface PreviewStructureSource {

    List<PreviewStructure> scanStructures(int minChunkX, int minChunkZ, int maxChunkX, int maxChunkZ);
}
