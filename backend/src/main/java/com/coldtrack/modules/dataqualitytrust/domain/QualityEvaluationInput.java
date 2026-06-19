package com.coldtrack.modules.dataqualitytrust.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record QualityEvaluationInput(
        UUID tenantId,
        UUID shipmentId,
        UUID batchId,
        QualityPolicyVersion policyVersion,
        String rawFileChecksum,
        String status,
        int totalRowCount,
        int normalizedRowCount,
        int rejectedRowCount,
        int duplicateRowCount,
        Instant receivedAt,
        Instant completedAt,
        List<ImportRowInput> rows,
        List<ObservationInput> observations) {

    public QualityEvaluationInput {
        requireValue(tenantId, "Tenant id");
        requireValue(shipmentId, "Shipment id");
        requireValue(batchId, "Observation import batch id");
        requireValue(policyVersion, "Quality policy version");
        requireText(rawFileChecksum, "Raw file checksum");
        requireText(status, "Import batch status");
        requireValue(receivedAt, "Received timestamp");
        requireValue(completedAt, "Completed timestamp");
        requireNonNegative(totalRowCount, "Total row count");
        requireNonNegative(normalizedRowCount, "Normalized row count");
        requireNonNegative(rejectedRowCount, "Rejected row count");
        requireNonNegative(duplicateRowCount, "Duplicate row count");
        if (!"COMPLETED".equals(status)) {
            throw new IllegalArgumentException("Quality evaluation requires a completed import batch");
        }
        rows = List.copyOf(requireValue(rows, "Import row input"));
        observations = List.copyOf(requireValue(observations, "Observation input"));
        if (rows.size() != totalRowCount) {
            throw new IllegalArgumentException("Total row count must match import row input");
        }
        int outcomeTotal = normalizedRowCount + rejectedRowCount + duplicateRowCount;
        if (outcomeTotal != totalRowCount) {
            throw new IllegalArgumentException("Terminal row counts must match total row count");
        }
        if (countRows(rows, "NORMALIZED") != normalizedRowCount
                || countRows(rows, "REJECTED") != rejectedRowCount
                || countRows(rows, "DUPLICATE") != duplicateRowCount) {
            throw new IllegalArgumentException("Import row outcomes must match batch counts");
        }
        if (observations.size() != normalizedRowCount) {
            throw new IllegalArgumentException("Observation input count must match normalized row count");
        }
    }

    public record ImportRowInput(
            UUID importRowId,
            int rowNumber,
            String rawContent,
            String occurredAtRaw,
            String temperatureCelsiusRaw,
            String sourceReference,
            String outcome,
            String rejectionReason,
            UUID observationId) {

        public ImportRowInput {
            requireValue(importRowId, "Import row id");
            if (rowNumber <= 0) {
                throw new IllegalArgumentException("Import row number must be positive");
            }
            requireValue(rawContent, "Raw content");
            requireText(outcome, "Import row outcome");
        }

        public boolean hasOutcome(String expectedOutcome) {
            return outcome.equals(expectedOutcome);
        }
    }

    public record ObservationInput(
            UUID observationId,
            UUID importRowId,
            String type,
            BigDecimal temperatureCelsius,
            String source,
            String sourceReference,
            Instant occurredAt,
            Instant recordedAt) {

        public ObservationInput {
            requireValue(observationId, "Observation id");
            requireValue(importRowId, "Import row id");
            requireText(type, "Observation type");
            requireValue(temperatureCelsius, "Temperature Celsius");
            requireText(source, "Observation source");
            requireValue(occurredAt, "Occurred timestamp");
            requireValue(recordedAt, "Recorded timestamp");
        }
    }

    private static void requireNonNegative(int value, String field) {
        if (value < 0) {
            throw new IllegalArgumentException(field + " cannot be negative");
        }
    }

    private static long countRows(List<ImportRowInput> rows, String outcome) {
        return rows.stream()
                .filter(row -> row.hasOutcome(outcome))
                .count();
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value;
    }

    private static <T> T requireValue(T value, String field) {
        if (value == null) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value;
    }
}
