package com.coldtrack.modules.diagnosis.domain.events;

import com.coldtrack.modules.diagnosis.domain.DiagnosticRun;
import com.coldtrack.shared.contracts.PolicyVersionSet;
import com.coldtrack.shared.events.DomainEvent;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

public record DiagnosticRunCompleted(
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
        UUID runId,
        UUID shipmentId,
        UUID evidencePackageId,
        PolicyVersionSet policyVersionSet,
        String diagnosisPolicyVersion,
        String diagnosticInputHash,
        String outcome,
        int ruleEvaluationCount) implements DomainEvent {

    public static DiagnosticRunCompleted now(DiagnosticRun run) {
        DiagnosticRun requiredRun = requireValue(run, "Diagnostic run");
        return new DiagnosticRunCompleted(
                deterministicEventId(requiredRun),
                "DiagnosticRunCompleted",
                1,
                requiredRun.tenantId(),
                requiredRun.actorId(),
                requiredRun.id().value(),
                requiredRun.correlationId(),
                null,
                requiredRun.completedAt(),
                requiredRun.completedAt(),
                requiredRun.id().value(),
                requiredRun.shipmentId(),
                requiredRun.evidencePackageId(),
                requiredRun.policyVersionSet(),
                requiredRun.policyVersion().name(),
                requiredRun.inputHash().value(),
                requiredRun.outcome().name(),
                requiredRun.ruleEvaluations().size());
    }

    private static <T> T requireValue(T value, String field) {
        if (value == null) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value;
    }

    private static UUID deterministicEventId(DiagnosticRun run) {
        String key = "DiagnosticRunCompleted|" + run.id().value() + "|" + run.inputHash().value() + "|"
                + run.outcome().name();
        return UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8));
    }
}
