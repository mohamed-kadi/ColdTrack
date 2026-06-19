package com.coldtrack.modules.diagnosis.domain;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public record DiagnosticRuleEvaluation(
        UUID id,
        DiagnosticRuleId ruleId,
        DiagnosticRuleResult result,
        DiagnosticOutcome outcome,
        String explanation,
        List<DiagnosticEvidenceReference> evidenceReferences) {

    public DiagnosticRuleEvaluation {
        Objects.requireNonNull(id, "Diagnostic rule evaluation id is required");
        Objects.requireNonNull(ruleId, "Diagnostic rule id is required");
        Objects.requireNonNull(result, "Diagnostic rule result is required");
        Objects.requireNonNull(outcome, "Diagnostic outcome is required");
        if (explanation == null || explanation.isBlank()) {
            throw new IllegalArgumentException("Diagnostic rule explanation is required");
        }
        explanation = explanation.trim();
        evidenceReferences = List.copyOf(evidenceReferences == null ? List.of() : evidenceReferences);
        if (evidenceReferences.isEmpty()) {
            throw new IllegalArgumentException("Diagnostic rule evaluation requires at least one evidence reference");
        }
    }

    public static DiagnosticRuleEvaluation from(DiagnosticRunId runId, DiagnosticFinding finding) {
        DiagnosticRunId requiredRunId = Objects.requireNonNull(runId, "Diagnostic run id is required");
        DiagnosticFinding requiredFinding = Objects.requireNonNull(finding, "Diagnostic finding is required");
        return new DiagnosticRuleEvaluation(
                deterministicId(requiredRunId, requiredFinding),
                requiredFinding.ruleId(),
                requiredFinding.result(),
                requiredFinding.outcome(),
                requiredFinding.explanation(),
                requiredFinding.evidenceReferences());
    }

    public static DiagnosticRuleEvaluation rehydrate(
            UUID id,
            DiagnosticRuleId ruleId,
            DiagnosticRuleResult result,
            DiagnosticOutcome outcome,
            String explanation,
            List<DiagnosticEvidenceReference> evidenceReferences) {
        return new DiagnosticRuleEvaluation(id, ruleId, result, outcome, explanation, evidenceReferences);
    }

    private static UUID deterministicId(DiagnosticRunId runId, DiagnosticFinding finding) {
        StringBuilder key = new StringBuilder()
                .append(runId.value())
                .append('|')
                .append(finding.ruleId().value())
                .append('|')
                .append(finding.result().name())
                .append('|')
                .append(finding.outcome().name())
                .append('|')
                .append(finding.explanation());
        finding.evidenceReferences().stream()
                .map(DiagnosticEvidenceReference::canonicalKey)
                .sorted()
                .forEach(reference -> key.append('|').append(reference));
        return UUID.nameUUIDFromBytes(key.toString().getBytes(StandardCharsets.UTF_8));
    }
}
