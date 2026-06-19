package com.coldtrack.shared.contracts;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ObservationBatchSnapshot(
        UUID batchId,
        UUID tenantId,
        UUID shipmentId,
        String rawFileChecksum,
        String status,
        int totalRowCount,
        int normalizedRowCount,
        int rejectedRowCount,
        int duplicateRowCount,
        Instant receivedAt,
        Instant completedAt,
        List<ImportRowSnapshot> rows,
        List<ObservationSnapshot> observations) {

    public ObservationBatchSnapshot {
        rows = List.copyOf(rows);
        observations = List.copyOf(observations);
    }

    public record ImportRowSnapshot(
            UUID importRowId,
            int rowNumber,
            String rawContent,
            String occurredAtRaw,
            String temperatureCelsiusRaw,
            String sourceReference,
            String outcome,
            String rejectionReason,
            UUID observationId) {}

    public record ObservationSnapshot(
            UUID observationId,
            UUID importRowId,
            String type,
            BigDecimal temperatureCelsius,
            String source,
            String sourceReference,
            Instant occurredAt,
            Instant recordedAt) {}
}
