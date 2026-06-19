package com.coldtrack.modules.diagnosis.domain.events;

import com.coldtrack.modules.diagnosis.domain.DiagnosticEvidenceReference;
import com.coldtrack.modules.diagnosis.domain.DiagnosticRuleId;
import com.coldtrack.modules.diagnosis.domain.ResponsibilityAttribution;
import com.coldtrack.modules.diagnosis.domain.Verdict;
import com.coldtrack.shared.events.DomainEvent;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ResponsibilityAttributed(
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
        String responsiblePartyType,
        UUID responsiblePartyReference,
        BigDecimal responsibilityPercentage,
        BigDecimal attributionConfidence,
        List<DiagnosticEvidenceReference> evidenceReferences,
        List<String> ruleReferences) implements DomainEvent {

    public ResponsibilityAttributed {
        evidenceReferences = evidenceReferences == null ? List.of() : List.copyOf(evidenceReferences);
        ruleReferences = ruleReferences == null ? List.of() : List.copyOf(ruleReferences);
    }

    public static ResponsibilityAttributed from(Verdict verdict, ResponsibilityAttribution attribution) {
        Verdict requiredVerdict = requireValue(verdict, "Verdict");
        ResponsibilityAttribution requiredAttribution = requireValue(attribution, "Responsibility attribution");
        return new ResponsibilityAttributed(
                deterministicEventId(requiredVerdict, requiredAttribution),
                "ResponsibilityAttributed",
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
                requiredAttribution.responsiblePartyType().name(),
                requiredAttribution.responsiblePartyReference() == null
                        ? null
                        : requiredAttribution.responsiblePartyReference().value(),
                requiredAttribution.percentage().value(),
                requiredAttribution.confidence().value(),
                requiredAttribution.decisionTrace().evidenceReferences(),
                requiredAttribution.decisionTrace().ruleReferences().stream()
                        .map(DiagnosticRuleId::value)
                        .toList());
    }

    private static UUID deterministicEventId(Verdict verdict, ResponsibilityAttribution attribution) {
        String key = "ResponsibilityAttributed|" + verdict.id().value() + "|" + attribution.id().value();
        return UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8));
    }

    private static <T> T requireValue(T value, String field) {
        if (value == null) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value;
    }
}
