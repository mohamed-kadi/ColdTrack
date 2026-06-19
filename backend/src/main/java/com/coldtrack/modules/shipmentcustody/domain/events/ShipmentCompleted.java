package com.coldtrack.modules.shipmentcustody.domain.events;

import com.coldtrack.shared.events.DomainEvent;
import java.time.Instant;
import java.util.UUID;

public record ShipmentCompleted(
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
        UUID finalParticipantId,
        Instant completedAt) implements DomainEvent {

    public static ShipmentCompleted now(
            UUID shipmentId,
            UUID tenantId,
            UUID actorId,
            UUID correlationId,
            UUID causationId,
            UUID finalParticipantId,
            Instant completedAt) {
        return new ShipmentCompleted(
                UUID.randomUUID(),
                "ShipmentCompleted",
                1,
                tenantId,
                actorId,
                shipmentId,
                correlationId,
                causationId,
                completedAt,
                Instant.now(),
                finalParticipantId,
                completedAt);
    }
}
