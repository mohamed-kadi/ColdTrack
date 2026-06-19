package com.coldtrack.modules.observationsinspections.domain;

public record ObservationNormalizationResult(
        ObservationImportRow importRow,
        Observation observation,
        ObservationSourceFactKey sourceFactKey) {

    public ObservationNormalizationResult {
        if (importRow == null) {
            throw new IllegalArgumentException("Import row is required");
        }
        if (importRow.outcome() == ImportRowOutcome.NORMALIZED && observation == null) {
            throw new IllegalArgumentException("Normalized result requires an observation");
        }
        if (importRow.outcome() != ImportRowOutcome.NORMALIZED && observation != null) {
            throw new IllegalArgumentException("Only normalized results may carry an observation");
        }
    }

    public static ObservationNormalizationResult normalized(
            ObservationImportRow importRow,
            Observation observation,
            ObservationSourceFactKey sourceFactKey) {
        return new ObservationNormalizationResult(importRow, observation, sourceFactKey);
    }

    public static ObservationNormalizationResult rejected(ObservationImportRow importRow) {
        return new ObservationNormalizationResult(importRow, null, null);
    }

    public static ObservationNormalizationResult duplicate(
            ObservationImportRow importRow,
            ObservationSourceFactKey sourceFactKey) {
        return new ObservationNormalizationResult(importRow, null, sourceFactKey);
    }
}
