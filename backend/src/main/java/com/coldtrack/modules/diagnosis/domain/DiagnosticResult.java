package com.coldtrack.modules.diagnosis.domain;

import java.util.List;
import java.util.Objects;

public record DiagnosticResult(
        DiagnosisPolicyVersion policyVersion,
        DiagnosticOutcome outcome,
        List<DiagnosticFinding> findings) {

    public DiagnosticResult {
        Objects.requireNonNull(policyVersion, "Diagnosis policy version is required");
        Objects.requireNonNull(outcome, "Diagnostic outcome is required");
        findings = List.copyOf(findings == null ? List.of() : findings);
        if (findings.isEmpty()) {
            throw new IllegalArgumentException("Diagnostic result requires at least one finding");
        }
    }

    public static DiagnosticResult of(
            DiagnosisPolicyVersion policyVersion,
            DiagnosticOutcome outcome,
            List<DiagnosticFinding> findings) {
        return new DiagnosticResult(policyVersion, outcome, findings);
    }
}
