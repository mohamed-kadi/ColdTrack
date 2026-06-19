package com.coldtrack.modules.diagnosis.presentation.messaging;

import com.coldtrack.modules.diagnosis.application.IssueVerdictService;
import com.coldtrack.modules.diagnosis.domain.DiagnosisPolicyVersion;
import com.coldtrack.modules.diagnosis.domain.DiagnosticInputHash;
import com.coldtrack.modules.diagnosis.domain.DiagnosticOutcome;
import com.coldtrack.platform.outbox.RelayedOutboxEvent;
import com.coldtrack.shared.contracts.PolicyVersionSet;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.UUID;

public record DiagnosticRunCompletedPayload(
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
        int ruleEvaluationCount) {

    static DiagnosticRunCompletedPayload fromJson(ObjectMapper objectMapper, String payload) {
        try {
            return objectMapper.readValue(payload, DiagnosticRunCompletedPayload.class);
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("DiagnosticRunCompleted payload could not be read", exception);
        }
    }

    IssueVerdictService.DiagnosticRunCompletedCommand toCommand(RelayedOutboxEvent event) {
        requireMatching(event.eventId(), eventId, "eventId");
        requireMatching(event.eventType(), eventType, "eventType");
        requireMatching(event.eventVersion(), eventVersion, "eventVersion");
        requireMatching(event.tenantId(), tenantId, "tenantId");
        requireMatching(event.actorId(), actorId, "actorId");
        requireMatching(event.aggregateId(), aggregateId, "aggregateId");
        requireMatching(event.correlationId(), correlationId, "correlationId");
        requireMatching(event.occurredAt(), occurredAt, "occurredAt");
        requireMatching(event.recordedAt(), recordedAt, "recordedAt");
        requireMatching(aggregateId, runId, "runId");
        requireValue(shipmentId, "shipmentId");
        requireValue(evidencePackageId, "evidencePackageId");
        requireValue(policyVersionSet, "policyVersionSet");
        requireValue(diagnosisPolicyVersion, "diagnosisPolicyVersion");
        requireValue(diagnosticInputHash, "diagnosticInputHash");
        requireValue(outcome, "outcome");
        if (!diagnosisPolicyVersion.equals(policyVersionSet.diagnosisPolicyVersion())) {
            throw new IllegalArgumentException(
                    "DiagnosticRunCompleted diagnosisPolicyVersion does not match PolicyVersionSet");
        }

        return new IssueVerdictService.DiagnosticRunCompletedCommand(
                eventId,
                tenantId,
                actorId,
                runId,
                shipmentId,
                evidencePackageId,
                correlationId,
                occurredAt,
                recordedAt,
                DiagnosisPolicyVersion.from(diagnosisPolicyVersion),
                DiagnosticInputHash.of(diagnosticInputHash),
                DiagnosticOutcome.valueOf(outcome),
                ruleEvaluationCount);
    }

    private static <T> void requireMatching(T left, T right, String field) {
        if (left == null || !left.equals(right)) {
            throw new IllegalArgumentException("DiagnosticRunCompleted " + field + " does not match relay metadata");
        }
    }

    private static <T> T requireValue(T value, String field) {
        if (value == null) {
            throw new IllegalArgumentException("DiagnosticRunCompleted " + field + " is required");
        }
        return value;
    }
}
