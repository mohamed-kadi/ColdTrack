package com.coldtrack.modules.dataqualitytrust.presentation.messaging;

import com.coldtrack.modules.dataqualitytrust.application.EvaluateObservationStreamService;
import com.coldtrack.platform.outbox.RelayedOutboxEvent;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.UUID;

public record ObservationBatchImportedPayload(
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
        int duplicateRowCount) {

    static ObservationBatchImportedPayload fromJson(ObjectMapper objectMapper, String payload) {
        try {
            return objectMapper.readValue(payload, ObservationBatchImportedPayload.class);
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("ObservationBatchImported payload could not be read", exception);
        }
    }

    EvaluateObservationStreamService.ObservationBatchImportedCommand toCommand(RelayedOutboxEvent event) {
        requireMatching(event.eventId(), eventId, "eventId");
        requireMatching(event.eventType(), eventType, "eventType");
        requireMatching(event.eventVersion(), eventVersion, "eventVersion");
        requireMatching(event.tenantId(), tenantId, "tenantId");
        requireMatching(event.actorId(), actorId, "actorId");
        requireMatching(event.aggregateId(), aggregateId, "aggregateId");
        requireMatching(event.correlationId(), correlationId, "correlationId");
        requireMatching(event.occurredAt(), occurredAt, "occurredAt");
        requireMatching(event.recordedAt(), recordedAt, "recordedAt");
        requireMatching(aggregateId, batchId, "batchId");
        requireValue(shipmentId, "shipmentId");

        return new EvaluateObservationStreamService.ObservationBatchImportedCommand(
                eventId,
                tenantId,
                actorId,
                shipmentId,
                batchId,
                correlationId,
                occurredAt,
                recordedAt);
    }

    private static <T> void requireMatching(T left, T right, String field) {
        if (left == null || !left.equals(right)) {
            throw new IllegalArgumentException("ObservationBatchImported " + field + " does not match relay metadata");
        }
    }

    private static <T> T requireValue(T value, String field) {
        if (value == null) {
            throw new IllegalArgumentException("ObservationBatchImported " + field + " is required");
        }
        return value;
    }
}
