package com.coldtrack.shared.events;

import java.time.Instant;
import java.util.UUID;

public interface DomainEvent {

    UUID eventId();

    String eventType();

    int eventVersion();

    UUID tenantId();

    UUID actorId();

    UUID aggregateId();

    UUID correlationId();

    UUID causationId();

    Instant occurredAt();

    Instant recordedAt();
}
