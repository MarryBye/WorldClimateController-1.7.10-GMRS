package com.marrybye.worldclimatecontroller.common.audit;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** Immutable numerical audit result for an area of a world (no chunks are generated). */
public final class AuditReport {

    public final int areaChunks;
    public final int columns;
    public final boolean wrapMode;
    public final boolean layerInjected;
    public final String mode;
    public final String reason;
    public final long seed;
    public final String worldTypeId;
    public final int algorithmVersion;
    public final int climateVariation;
    public final int biomeRegionSize;
    public final String catalogHash;
    public final String adapterId;
    public final int catalogRegistered;
    public final int catalogAccepted;
    public final Map<String, Integer> catalogAcceptedByProvenance;
    public final Map<String, Integer> catalogRejectedByReason;
    public final int catalogJsonApplied;
    public final int catalogJsonUnmatched;
    public final int catalogDisabled;
    public final int catalogReplacedLower;
    public final List<String> missingDescriptors;
    public final int oceanOnLand;
    public final int landInWater;
    public final int classMismatchColumns;
    public final int borderClassChanges;
    public final int rawBorderClassChanges;
    public final int heightJumpEdges;
    public final int rawHeightJumpEdges;
    public final long selected;
    public final long rareSelections;
    public final long terrainClassExpansions;
    public final long climateRelaxations;
    public final long vanillaFallbacks;
    public final Map<String, Long> selectionByRole;

    AuditReport(Builder builder) {
        this.areaChunks = builder.areaChunks;
        this.columns = builder.columns;
        this.wrapMode = builder.wrapMode;
        this.layerInjected = builder.layerInjected;
        this.mode = builder.mode;
        this.reason = builder.reason;
        this.seed = builder.seed;
        this.worldTypeId = builder.worldTypeId;
        this.algorithmVersion = builder.algorithmVersion;
        this.climateVariation = builder.climateVariation;
        this.biomeRegionSize = builder.biomeRegionSize;
        this.catalogHash = builder.catalogHash;
        this.adapterId = builder.adapterId;
        this.catalogRegistered = builder.catalogRegistered;
        this.catalogAccepted = builder.catalogAccepted;
        this.catalogAcceptedByProvenance = Collections
            .unmodifiableMap(new java.util.LinkedHashMap<String, Integer>(builder.catalogAcceptedByProvenance));
        this.catalogRejectedByReason = Collections
            .unmodifiableMap(new java.util.LinkedHashMap<String, Integer>(builder.catalogRejectedByReason));
        this.catalogJsonApplied = builder.catalogJsonApplied;
        this.catalogJsonUnmatched = builder.catalogJsonUnmatched;
        this.catalogDisabled = builder.catalogDisabled;
        this.catalogReplacedLower = builder.catalogReplacedLower;
        this.missingDescriptors = Collections.unmodifiableList(new ArrayList<String>(builder.missingDescriptors));
        this.oceanOnLand = builder.oceanOnLand;
        this.landInWater = builder.landInWater;
        this.classMismatchColumns = builder.classMismatchColumns;
        this.borderClassChanges = builder.borderClassChanges;
        this.rawBorderClassChanges = builder.rawBorderClassChanges;
        this.heightJumpEdges = builder.heightJumpEdges;
        this.rawHeightJumpEdges = builder.rawHeightJumpEdges;
        this.selected = builder.selected;
        this.rareSelections = builder.rareSelections;
        this.terrainClassExpansions = builder.terrainClassExpansions;
        this.climateRelaxations = builder.climateRelaxations;
        this.vanillaFallbacks = builder.vanillaFallbacks;
        this.selectionByRole = Collections
            .unmodifiableMap(new java.util.LinkedHashMap<String, Long>(builder.selectionByRole));
    }

    public List<String> formatLines() {
        List<String> lines = new ArrayList<String>();
        lines.add(
            "WCC audit (" + areaChunks
                + "x"
                + areaChunks
                + " chunks = "
                + columns
                + " quart columns, sampled from GenLayer stack without generating chunks)");
        lines.add(
            "Mode: " + mode
                + " (reason="
                + reason
                + "), WRAP active="
                + wrapMode
                + ", layerInjected="
                + layerInjected
                + ", adapter="
                + adapterId);
        lines.add(
            "Seed=" + seed
                + ", worldType="
                + worldTypeId
                + ", algorithmVersion="
                + algorithmVersion
                + ", climateVariation="
                + climateVariation
                + ", biomeRegionSize="
                + biomeRegionSize
                + ", catalogHash="
                + (catalogHash.isEmpty() ? "<none>" : catalogHash));
        lines.add(
            "Catalog: registeredBiomes=" + catalogRegistered
                + ", accepted="
                + catalogAccepted
                + " "
                + catalogAcceptedByProvenance
                + ", rejected="
                + catalogRejectedByReason
                + ", jsonApplied="
                + catalogJsonApplied
                + ", jsonUnmatched="
                + catalogJsonUnmatched
                + ", disabled="
                + catalogDisabled
                + ", replacedLower="
                + catalogReplacedLower);
        lines.add(
            "Biomes without descriptor: " + (missingDescriptors.isEmpty() ? "none" : missingDescriptors.toString()));
        lines.add(
            "Role safety: ocean/river on land=" + oceanOnLand
                + ", land in water="
                + landInWater
                + " (of "
                + columns
                + " columns)");
        lines.add(
            "Terrain classes: mismatch columns=" + classMismatchColumns
                + "/"
                + columns
                + ", border class changes wcc="
                + borderClassChanges
                + " raw="
                + rawBorderClassChanges
                + ", height-jump edges (class delta > 24 blocks) wcc="
                + heightJumpEdges
                + " raw="
                + rawHeightJumpEdges);
        if (wrapMode) {
            lines.add(
                "Selection metrics (includes layer margins): selected=" + selected
                    + ", rare="
                    + rareSelections
                    + ", terrainClassExpansions="
                    + terrainClassExpansions
                    + ", climateRelaxations="
                    + climateRelaxations
                    + ", vanillaFallbacks="
                    + vanillaFallbacks
                    + ", byRole="
                    + selectionByRole);
        } else {
            lines.add("Selection metrics: not applicable (PASSIVE mode does not run WCC selection)");
        }
        return lines;
    }

    static final class Builder {

        int areaChunks;
        int columns;
        boolean wrapMode;
        boolean layerInjected;
        String mode = "PASSIVE";
        String reason = "";
        long seed;
        String worldTypeId = "default";
        int algorithmVersion;
        int climateVariation;
        int biomeRegionSize;
        String catalogHash = "";
        String adapterId = "none";
        int catalogRegistered;
        int catalogAccepted;
        final Map<String, Integer> catalogAcceptedByProvenance = new java.util.LinkedHashMap<String, Integer>();
        final Map<String, Integer> catalogRejectedByReason = new java.util.LinkedHashMap<String, Integer>();
        int catalogJsonApplied;
        int catalogJsonUnmatched;
        int catalogDisabled;
        int catalogReplacedLower;
        final List<String> missingDescriptors = new ArrayList<String>();
        int oceanOnLand;
        int landInWater;
        int classMismatchColumns;
        int borderClassChanges;
        int rawBorderClassChanges;
        int heightJumpEdges;
        int rawHeightJumpEdges;
        long selected;
        long rareSelections;
        long terrainClassExpansions;
        long climateRelaxations;
        long vanillaFallbacks;
        final Map<String, Long> selectionByRole = new java.util.LinkedHashMap<String, Long>();
    }
}
