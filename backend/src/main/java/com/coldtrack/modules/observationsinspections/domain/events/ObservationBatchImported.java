package com.coldtrack.modules.observationsinspections.domain.events;

import com.coldtrack.modules.observationsinspections.domain.CsvFileChecksum;
import com.coldtrack.modules.observationsinspections.domain.ImportRowCounts;
import com.coldtrack.shared.events.DomainEvent;
import java.time.Instant;
import java.util.UUID;

public record ObservationBatchImported(
        UUID eventId,
        String eventType,
        int eventVersion,
        UUID tenantId,
        UUID actorId,
        UUID aggregateId,
        UUID correlationId,
        UUID causationId,
        Instant occurredAt,
        Instant recordedAt,
        UUID batchId,
        UUID shipmentId,
        String checksum,
        int totalRowCount,
        int normalizedRowCount,
        int rejectedRowCount,
        int duplicateRowCount) implements DomainEvent {

    public static ObservationBatchImported now(
            UUID batchId,
            UUID tenantId,
            UUID actorId,
            UUID correlationId,
            UUID shipmentId,
            CsvFileChecksum checksum,
            ImportRowCounts counts,
            Instant completedAt) {
        return new ObservationBatchImported(
                UUID.randomUUID(),
                "ObservationBatchImported",
                1,
                requireValue(tenantId, "Tenant id"),
                requireValue(actorId, "Actor id"),
                requireValue(batchId, "Batch id"),
                requireValue(correlationId, "Correlation id"),
                null,
                requireValue(completedAt, "Completed timestamp"),
                Instant.now(),
                batchId,
                requireValue(shipmentId, "Shipment id"),
                requireValue(checksum, "CSV checksum").value(),
                requireValue(counts, "Import row counts").total(),
                counts.normalized(),
                counts.rejected(),
                counts.duplicate());
    }

    private static <T> T requireValue(T value, String field) {
        if (value == null) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value;
    }
}
