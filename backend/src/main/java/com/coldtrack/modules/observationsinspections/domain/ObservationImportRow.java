package com.coldtrack.modules.observationsinspections.domain;

import java.util.UUID;

public record ObservationImportRow(
        UUID id,
        UUID tenantId,
        UUID batchId,
        ImportRowNumber rowNumber,
        RawCsvRow rawContent,
        String occurredAtRaw,
        String temperatureCelsiusRaw,
        SourceReference sourceReference,
        ImportRowOutcome outcome,
        ImportRejectionReason rejectionReason,
        UUID observationId) {

    public ObservationImportRow {
        if (id == null || tenantId == null || batchId == null || rowNumber == null || rawContent == null) {
            throw new IllegalArgumentException("Import row id, tenant, batch, number, and raw content are required");
        }
        if (outcome == null) {
            throw new IllegalArgumentException("Import row outcome is required");
        }
        validateTerminalOutcome(outcome, rejectionReason, observationId);
    }

    public static ObservationImportRow normalized(
            UUID id,
            UUID tenantId,
            UUID batchId,
            ImportRowNumber rowNumber,
            RawCsvRow rawContent,
            String occurredAtRaw,
            String temperatureCelsiusRaw,
            SourceReference sourceReference,
            UUID observationId) {
        return new ObservationImportRow(
                id,
                tenantId,
                batchId,
                rowNumber,
                rawContent,
                occurredAtRaw,
                temperatureCelsiusRaw,
                sourceReference,
                ImportRowOutcome.NORMALIZED,
                null,
                observationId);
    }

    public static ObservationImportRow rejected(
            UUID id,
            UUID tenantId,
            UUID batchId,
            ImportRowNumber rowNumber,
            RawCsvRow rawContent,
            String occurredAtRaw,
            String temperatureCelsiusRaw,
            SourceReference sourceReference,
            ImportRejectionReason rejectionReason) {
        return new ObservationImportRow(
                id,
                tenantId,
                batchId,
                rowNumber,
                rawContent,
                occurredAtRaw,
                temperatureCelsiusRaw,
                sourceReference,
                ImportRowOutcome.REJECTED,
                rejectionReason,
                null);
    }

    public static ObservationImportRow duplicate(
            UUID id,
            UUID tenantId,
            UUID batchId,
            ImportRowNumber rowNumber,
            RawCsvRow rawContent,
            String occurredAtRaw,
            String temperatureCelsiusRaw,
            SourceReference sourceReference) {
        return new ObservationImportRow(
                id,
                tenantId,
                batchId,
                rowNumber,
                rawContent,
                occurredAtRaw,
                temperatureCelsiusRaw,
                sourceReference,
                ImportRowOutcome.DUPLICATE,
                null,
                null);
    }

    private static void validateTerminalOutcome(
            ImportRowOutcome outcome,
            ImportRejectionReason rejectionReason,
            UUID observationId) {
        if (outcome == ImportRowOutcome.NORMALIZED && (observationId == null || rejectionReason != null)) {
            throw new IllegalArgumentException("Normalized rows require exactly one observation reference");
        }
        if (outcome == ImportRowOutcome.REJECTED && (rejectionReason == null || observationId != null)) {
            throw new IllegalArgumentException("Rejected rows require a rejection reason and no observation reference");
        }
        if (outcome == ImportRowOutcome.DUPLICATE && (rejectionReason != null || observationId != null)) {
            throw new IllegalArgumentException("Duplicate rows cannot reference a rejection or appended observation");
        }
    }
}
