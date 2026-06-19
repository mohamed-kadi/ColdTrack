package com.coldtrack.platform.outbox;

import java.time.Instant;
import java.util.UUID;

public record RelayedOutboxEvent(
        String sourceTable,
        UUID eventId,
        UUID aggregateId,
        String eventType,
        int eventVersion,
        UUID tenantId,
        UUID actorId,
        UUID correlationId,
        UUID causationId,
        String payload,
        Instant occurredAt,
        Instant recordedAt) {
}
