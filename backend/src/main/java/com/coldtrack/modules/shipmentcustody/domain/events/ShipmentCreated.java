package com.coldtrack.modules.shipmentcustody.domain.events;

import com.coldtrack.shared.events.DomainEvent;
import java.time.Instant;
import java.util.UUID;

public record ShipmentCreated(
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
        String trackingReference,
        String origin,
        String destination,
        UUID startingParticipantId,
        Instant custodyStartedAt) implements DomainEvent {

    public static ShipmentCreated now(
            UUID shipmentId,
            UUID tenantId,
            UUID actorId,
            UUID correlationId,
            String trackingReference,
            String origin,
            String destination,
            UUID startingParticipantId,
            Instant custodyStartedAt) {
        Instant recordedAt = Instant.now();
        return new ShipmentCreated(
                UUID.randomUUID(),
                "ShipmentCreated",
                1,
                tenantId,
                actorId,
                shipmentId,
                correlationId,
                null,
                custodyStartedAt,
                recordedAt,
                trackingReference,
                origin,
                destination,
                startingParticipantId,
                custodyStartedAt);
    }
}
