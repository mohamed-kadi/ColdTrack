package com.coldtrack.modules.shipmentcustody.domain.events;

import com.coldtrack.shared.events.DomainEvent;
import java.time.Instant;
import java.util.UUID;

public record CustodyTransferred(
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
        UUID fromParticipantId,
        UUID toParticipantId,
        Instant transferredAt) implements DomainEvent {

    public static CustodyTransferred now(
            UUID shipmentId,
            UUID tenantId,
            UUID actorId,
            UUID correlationId,
            UUID causationId,
            UUID fromParticipantId,
            UUID toParticipantId,
            Instant transferredAt) {
        return new CustodyTransferred(
                UUID.randomUUID(),
                "CustodyTransferred",
                1,
                tenantId,
                actorId,
                shipmentId,
                correlationId,
                causationId,
                transferredAt,
                Instant.now(),
                fromParticipantId,
                toParticipantId,
                transferredAt);
    }
}
