package com.coldtrack.modules.dataqualitytrust.domain;

import java.util.UUID;

public record AffectedReference(
        Kind kind,
        UUID rowId,
        UUID observationId,
        GapWindow gapWindow) {

    public enum Kind {
        ROW,
        OBSERVATION,
        ROW_AND_OBSERVATION,
        GAP_WINDOW
    }

    public AffectedReference {
        if (kind == null) {
            throw new IllegalArgumentException("Affected reference kind is required");
        }
        validate(kind, rowId, observationId, gapWindow);
    }

    public static AffectedReference row(UUID rowId) {
        return new AffectedReference(Kind.ROW, requireUuid(rowId, "Row id"), null, null);
    }

    public static AffectedReference observation(UUID observationId) {
        return new AffectedReference(Kind.OBSERVATION, null, requireUuid(observationId, "Observation id"), null);
    }

    public static AffectedReference rowAndObservation(UUID rowId, UUID observationId) {
        return new AffectedReference(
                Kind.ROW_AND_OBSERVATION,
                requireUuid(rowId, "Row id"),
                requireUuid(observationId, "Observation id"),
                null);
    }

    public static AffectedReference gap(GapWindow gapWindow) {
        if (gapWindow == null) {
            throw new IllegalArgumentException("Gap window is required");
        }
        return new AffectedReference(Kind.GAP_WINDOW, null, null, gapWindow);
    }

    public String deterministicKey() {
        return switch (kind) {
            case ROW -> "ROW:" + rowId;
            case OBSERVATION -> "OBSERVATION:" + observationId;
            case ROW_AND_OBSERVATION -> "ROW_AND_OBSERVATION:" + rowId + ":" + observationId;
            case GAP_WINDOW -> "GAP_WINDOW:" + gapWindow.start() + ":" + gapWindow.end() + ":" + gapWindow.duration();
        };
    }

    private static void validate(Kind kind, UUID rowId, UUID observationId, GapWindow gapWindow) {
        if (kind == Kind.ROW && (rowId == null || observationId != null || gapWindow != null)) {
            throw new IllegalArgumentException("Row references require only a row id");
        }
        if (kind == Kind.OBSERVATION && (observationId == null || rowId != null || gapWindow != null)) {
            throw new IllegalArgumentException("Observation references require only an observation id");
        }
        if (kind == Kind.ROW_AND_OBSERVATION && (rowId == null || observationId == null || gapWindow != null)) {
            throw new IllegalArgumentException("Row and observation references require both identifiers");
        }
        if (kind == Kind.GAP_WINDOW && (gapWindow == null || rowId != null || observationId != null)) {
            throw new IllegalArgumentException("Gap references require only a gap window");
        }
    }

    private static UUID requireUuid(UUID value, String field) {
        if (value == null) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value;
    }
}
