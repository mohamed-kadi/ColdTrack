package com.coldtrack.modules.diagnosis.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class DiagnosisPolicyV1 implements DiagnosisPolicy {

    @Override
    public DiagnosisPolicyVersion version() {
        return DiagnosisPolicyVersion.DIAGNOSIS_POLICY_V1;
    }

    @Override
    public DiagnosticResult evaluate(DiagnosticInput input) {
        DiagnosticInput requiredInput = Objects.requireNonNull(input, "Diagnostic input is required");
        if (requiredInput.diagnosisPolicyVersion() != version()) {
            throw new IllegalArgumentException("Diagnostic input policy version is not supported by DIAGNOSIS_POLICY_V1");
        }

        List<DiagnosticFinding> findings = new ArrayList<>();
        findings.add(requiredReferenceFinding(
                "CONTRACT_SNAPSHOT_PRESENT",
                "CONTRACT_SNAPSHOT",
                "Evidence package references the immutable contract snapshot used for diagnosis.",
                "Evidence package does not reference an immutable contract snapshot.",
                requiredInput));
        findings.add(requiredReferenceFinding(
                "QUALITY_ASSESSMENT_PRESENT",
                "QUALITY_ASSESSMENT",
                "Evidence package references the immutable quality assessment used for diagnosis.",
                "Evidence package does not reference an immutable quality assessment.",
                requiredInput));
        findings.add(requiredReferenceFinding(
                "OBSERVATION_SET_PRESENT",
                "OBSERVATION_SET",
                "Evidence package references the immutable observation set used for diagnosis.",
                "Evidence package does not reference an immutable observation set.",
                requiredInput));

        boolean inconclusive = findings.stream()
                .anyMatch(finding -> finding.result() == DiagnosticRuleResult.INCONCLUSIVE);
        if (inconclusive) {
            return DiagnosticResult.of(version(), DiagnosticOutcome.INCONCLUSIVE, findings);
        }

        findings.add(DiagnosticFinding.of(
                "BREACH_EVIDENCE_PRESENT",
                DiagnosticRuleResult.NOT_APPLICABLE,
                DiagnosticOutcome.NO_BREACH,
                "No breach evidence is present in the immutable diagnostic input.",
                List.of(requiredInput.packageReference())));
        return DiagnosticResult.of(version(), DiagnosticOutcome.NO_BREACH, findings);
    }

    private DiagnosticFinding requiredReferenceFinding(
            String ruleId,
            String referenceType,
            String passedExplanation,
            String inconclusiveExplanation,
            DiagnosticInput input) {
        List<DiagnosticEvidenceReference> references = input.referencesOfType(referenceType);
        if (references.isEmpty()) {
            return DiagnosticFinding.of(
                    ruleId,
                    DiagnosticRuleResult.INCONCLUSIVE,
                    DiagnosticOutcome.INCONCLUSIVE,
                    inconclusiveExplanation,
                    List.of(input.packageReference()));
        }
        return DiagnosticFinding.of(
                ruleId,
                DiagnosticRuleResult.PASSED,
                DiagnosticOutcome.NO_BREACH,
                passedExplanation,
                references);
    }
}
