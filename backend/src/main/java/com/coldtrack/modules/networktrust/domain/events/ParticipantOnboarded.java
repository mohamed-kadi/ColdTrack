package com.coldtrack.modules.networktrust.domain.events;

import com.coldtrack.modules.networktrust.domain.ParticipantRole;
import com.coldtrack.shared.events.DomainEvent;
import java.time.Instant;
import java.util.UUID;

public record ParticipantOnboarded(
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
        UUID hubId,
        String name,
        ParticipantRole role) implements DomainEvent {

    public static ParticipantOnboarded now(
            UUID participantId,
            UUID hubId,
            UUID tenantId,
            UUID actorId,
            UUID correlationId,
            String name,
            ParticipantRole role) {
        Instant now = Instant.now();
        return new ParticipantOnboarded(
                UUID.randomUUID(),
                "ParticipantOnboarded",
                1,
                tenantId,
                actorId,
                participantId,
                correlationId,
                null,
                now,
                now,
                hubId,
                name,
                role);
    }
}
