package com.coldtrack.modules.diagnosis.domain.events;

import com.coldtrack.modules.diagnosis.domain.Verdict;
import com.coldtrack.shared.events.DomainEvent;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

public record VerdictIssued(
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
        UUID verdictId,
        UUID runId,
        UUID shipmentId,
        String verdictType,
        UUID evidencePackageId,
        int attributionCount) implements DomainEvent {

    public static VerdictIssued from(Verdict verdict) {
        Verdict requiredVerdict = requireValue(verdict, "Verdict");
        return new VerdictIssued(
                deterministicEventId(requiredVerdict),
                "VerdictIssued",
                1,
                requiredVerdict.tenantId(),
                requiredVerdict.actorId(),
                requiredVerdict.id().value(),
                requiredVerdict.correlationId(),
                requiredVerdict.causationId(),
                requiredVerdict.issuedAt(),
                requiredVerdict.issuedAt(),
                requiredVerdict.id().value(),
                requiredVerdict.diagnosticRunId().value(),
                requiredVerdict.shipmentId(),
                requiredVerdict.verdictType().name(),
                requiredVerdict.evidencePackageId(),
                requiredVerdict.attributions().size());
    }

    private static UUID deterministicEventId(Verdict verdict) {
        String key = "VerdictIssued|" + verdict.id().value() + "|" + verdict.diagnosticRunId().value();
        return UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8));
    }

    private static <T> T requireValue(T value, String field) {
        if (value == null) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value;
    }
}
