package com.coldtrack.modules.diagnosis.domain;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

public record DecisionTrace(
        List<DiagnosticEvidenceReference> evidenceReferences,
        List<DiagnosticRuleId> ruleReferences) {

    public DecisionTrace {
        evidenceReferences = List.copyOf(evidenceReferences == null ? List.of() : evidenceReferences).stream()
                .map(reference -> Objects.requireNonNull(reference, "Decision trace evidence reference is required"))
                .sorted(Comparator.comparing(DiagnosticEvidenceReference::canonicalKey))
                .toList();
        ruleReferences = List.copyOf(ruleReferences == null ? List.of() : ruleReferences).stream()
                .map(rule -> Objects.requireNonNull(rule, "Decision trace rule reference is required"))
                .sorted(Comparator.comparing(DiagnosticRuleId::value))
                .toList();
        if (evidenceReferences.isEmpty() || ruleReferences.isEmpty()) {
            throw new IllegalArgumentException("Decision trace requires evidence and rule references");
        }
    }

    public static DecisionTrace of(
            List<DiagnosticEvidenceReference> evidenceReferences,
            List<DiagnosticRuleId> ruleReferences) {
        return new DecisionTrace(evidenceReferences, ruleReferences);
    }

    public String canonicalKey() {
        StringBuilder key = new StringBuilder();
        evidenceReferences.forEach(reference -> key.append("evidence=").append(reference.canonicalKey()).append('|'));
        ruleReferences.forEach(rule -> key.append("rule=").append(rule.value()).append('|'));
        return key.toString();
    }
}
