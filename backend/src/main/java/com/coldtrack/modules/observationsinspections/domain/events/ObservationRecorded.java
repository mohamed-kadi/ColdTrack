package com.coldtrack.modules.observationsinspections.domain.events;

import com.coldtrack.modules.observationsinspections.domain.Observation;
import com.coldtrack.modules.observationsinspections.domain.ObservationSource;
import com.coldtrack.modules.observationsinspections.domain.ObservationType;
import com.coldtrack.shared.events.DomainEvent;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record ObservationRecorded(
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
        UUID observationId,
        UUID shipmentId,
        UUID batchId,
        ObservationType observationType,
        BigDecimal temperatureCelsius,
        ObservationSource source,
        String sourceReference,
        Instant observationOccurredAt,
        Instant observationRecordedAt) implements DomainEvent {

    public static ObservationRecorded now(
            Observation observation,
            UUID actorId,
            UUID correlationId,
            UUID causationId) {
        Instant recordedAt = Instant.now();
        return new ObservationRecorded(
                UUID.randomUUID(),
                "ObservationRecorded",
                1,
                observation.tenantId(),
                requireValue(actorId, "Actor id"),
                observation.shipmentId(),
                requireValue(correlationId, "Correlation id"),
                causationId,
                observation.occurredAt(),
                recordedAt,
                observation.id(),
                observation.shipmentId(),
                observation.batchId(),
                observation.type(),
                observation.temperatureCelsius().value(),
                observation.source(),
                observation.sourceReference() == null ? null : observation.sourceReference().value(),
                observation.occurredAt(),
                observation.recordedAt());
    }

    private static <T> T requireValue(T value, String field) {
        if (value == null) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value;
    }
}
