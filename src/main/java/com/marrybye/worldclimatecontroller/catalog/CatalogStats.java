package com.marrybye.worldclimatecontroller.catalog;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Immutable build statistics for a {@link BiomeCatalog}, used by {@code /wcc_audit} and diagnostics. */
public final class CatalogStats {

    private final int registeredBiomes;
    private final int accepted;
    private final int nonOverworld;
    private final int jsonApplied;
    private final int jsonUnmatched;
    private final int replacedLowerProvenance;
    private final Map<DescriptorProvenance, Integer> acceptedByProvenance;
    private final Map<String, Integer> rejectedByReason;
    private final List<String> disabledDescriptors;
    private final List<String> missingDescriptors;
    private final List<String> warnings;

    private CatalogStats(Builder builder) {
        this.registeredBiomes = builder.registeredBiomes;
        this.accepted = builder.accepted;
        this.nonOverworld = builder.nonOverworld;
        this.jsonApplied = builder.jsonApplied;
        this.jsonUnmatched = builder.jsonUnmatched;
        this.replacedLowerProvenance = builder.replacedLowerProvenance;
        this.acceptedByProvenance = Collections
            .unmodifiableMap(new EnumMap<DescriptorProvenance, Integer>(builder.acceptedByProvenance));
        this.rejectedByReason = Collections
            .unmodifiableMap(new LinkedHashMap<String, Integer>(builder.rejectedByReason));
        this.disabledDescriptors = Collections.unmodifiableList(new ArrayList<String>(builder.disabledDescriptors));
        this.missingDescriptors = Collections.unmodifiableList(new ArrayList<String>(builder.missingDescriptors));
        this.warnings = Collections.unmodifiableList(new ArrayList<String>(builder.warnings));
    }

    public int getRegisteredBiomes() {
        return registeredBiomes;
    }

    public int getAccepted() {
        return accepted;
    }

    public int getNonOverworld() {
        return nonOverworld;
    }

    public int getJsonApplied() {
        return jsonApplied;
    }

    public int getJsonUnmatched() {
        return jsonUnmatched;
    }

    public int getReplacedLowerProvenance() {
        return replacedLowerProvenance;
    }

    public Map<DescriptorProvenance, Integer> getAcceptedByProvenance() {
        return acceptedByProvenance;
    }

    public int getAccepted(DescriptorProvenance provenance) {
        Integer value = acceptedByProvenance.get(provenance);
        return value == null ? 0 : value.intValue();
    }

    public Map<String, Integer> getRejectedByReason() {
        return rejectedByReason;
    }

    public List<String> getDisabledDescriptors() {
        return disabledDescriptors;
    }

    public List<String> getMissingDescriptors() {
        return missingDescriptors;
    }

    public List<String> getWarnings() {
        return warnings;
    }

    static final class Builder {

        int registeredBiomes;
        int accepted;
        int nonOverworld;
        int jsonApplied;
        int jsonUnmatched;
        int replacedLowerProvenance;
        final EnumMap<DescriptorProvenance, Integer> acceptedByProvenance = new EnumMap<DescriptorProvenance, Integer>(
            DescriptorProvenance.class);
        final Map<String, Integer> rejectedByReason = new LinkedHashMap<String, Integer>();
        final List<String> disabledDescriptors = new ArrayList<String>();
        final List<String> missingDescriptors = new ArrayList<String>();
        final List<String> warnings = new ArrayList<String>();
        private static final int MAX_WARNINGS = 128;

        void accept(DescriptorProvenance provenance) {
            accepted++;
            Integer old = acceptedByProvenance.get(provenance);
            acceptedByProvenance.put(provenance, old == null ? 1 : old.intValue() + 1);
        }

        void reject(String reason) {
            Integer old = rejectedByReason.get(reason);
            rejectedByReason.put(reason, old == null ? 1 : old.intValue() + 1);
        }

        void disable(String label) {
            rejectedByReason.put("disabled-by-json", count("disabled-by-json") + 1);
            if (disabledDescriptors.size() < MAX_WARNINGS) {
                disabledDescriptors.add(label);
            }
        }

        void warning(String message) {
            if (message != null && warnings.size() < MAX_WARNINGS) {
                warnings.add(message);
            }
        }

        void missing(String label) {
            if (label != null && missingDescriptors.size() < MAX_WARNINGS) {
                missingDescriptors.add(label);
            }
        }

        private int count(String key) {
            Integer old = rejectedByReason.get(key);
            return old == null ? 0 : old.intValue();
        }

        CatalogStats build() {
            return new CatalogStats(this);
        }
    }
}
