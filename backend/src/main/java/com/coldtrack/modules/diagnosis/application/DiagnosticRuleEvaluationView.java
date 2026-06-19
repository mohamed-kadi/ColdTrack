package com.coldtrack.modules.diagnosis.application;

import com.coldtrack.modules.diagnosis.domain.DiagnosticEvidenceReference;
import com.coldtrack.modules.diagnosis.domain.DiagnosticRuleEvaluation;
import java.util.List;
import java.util.UUID;

public record DiagnosticRuleEvaluationView(
        UUID ruleEvaluationId,
        String ruleId,
        String result,
        String outcome,
        String explanation,
        List<DiagnosticEvidenceReference> evidenceReferences) {

    public DiagnosticRuleEvaluationView {
        evidenceReferences = evidenceReferences == null ? List.of() : List.copyOf(evidenceReferences);
    }

    public static DiagnosticRuleEvaluationView from(DiagnosticRuleEvaluation evaluation) {
        return new DiagnosticRuleEvaluationView(
                evaluation.id(),
                evaluation.ruleId().value(),
                evaluation.result().name(),
                evaluation.outcome().name(),
                evaluation.explanation(),
                evaluation.evidenceReferences());
    }
}
