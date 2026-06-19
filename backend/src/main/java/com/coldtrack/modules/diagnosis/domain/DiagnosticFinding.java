package com.coldtrack.modules.diagnosis.domain;

import java.util.List;
import java.util.Objects;

public record DiagnosticFinding(
        DiagnosticRuleId ruleId,
        DiagnosticRuleResult result,
        DiagnosticOutcome outcome,
        String explanation,
        List<DiagnosticEvidenceReference> evidenceReferences) {

    public DiagnosticFinding {
        Objects.requireNonNull(ruleId, "Diagnostic rule id is required");
        Objects.requireNonNull(result, "Diagnostic rule result is required");
        Objects.requireNonNull(outcome, "Diagnostic outcome is required");
        if (explanation == null || explanation.isBlank()) {
            throw new IllegalArgumentException("Diagnostic finding explanation is required");
        }
        explanation = explanation.trim();
        evidenceReferences = List.copyOf(evidenceReferences == null ? List.of() : evidenceReferences);
        if (evidenceReferences.isEmpty()) {
            throw new IllegalArgumentException("Diagnostic finding requires at least one evidence reference");
        }
    }

    public static DiagnosticFinding of(
            String ruleId,
            DiagnosticRuleResult result,
            DiagnosticOutcome outcome,
            String explanation,
            List<DiagnosticEvidenceReference> evidenceReferences) {
        return new DiagnosticFinding(
                DiagnosticRuleId.of(ruleId),
                result,
                outcome,
                explanation,
                evidenceReferences);
    }
}
