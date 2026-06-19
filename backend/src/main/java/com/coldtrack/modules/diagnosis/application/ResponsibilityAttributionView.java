package com.coldtrack.modules.diagnosis.application;

import com.coldtrack.modules.diagnosis.domain.DiagnosticEvidenceReference;
import com.coldtrack.modules.diagnosis.domain.ResponsibilityAttribution;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record ResponsibilityAttributionView(
        UUID attributionId,
        String responsiblePartyType,
        UUID responsiblePartyReference,
        BigDecimal responsibilityPercentage,
        BigDecimal attributionConfidence,
        String explanation,
        List<DiagnosticEvidenceReference> evidenceReferences,
        List<String> ruleReferences) {

    public ResponsibilityAttributionView {
        evidenceReferences = evidenceReferences == null ? List.of() : List.copyOf(evidenceReferences);
        ruleReferences = ruleReferences == null ? List.of() : List.copyOf(ruleReferences);
    }

    public static ResponsibilityAttributionView from(ResponsibilityAttribution attribution) {
        return new ResponsibilityAttributionView(
                attribution.id().value(),
                attribution.responsiblePartyType().name(),
                attribution.responsiblePartyReference() == null ? null : attribution.responsiblePartyReference().value(),
                attribution.percentage().value(),
                attribution.confidence().value(),
                attribution.explanation().value(),
                attribution.decisionTrace().evidenceReferences(),
                attribution.decisionTrace().ruleReferences().stream()
                        .map(rule -> rule.value())
                        .toList());
    }
}
