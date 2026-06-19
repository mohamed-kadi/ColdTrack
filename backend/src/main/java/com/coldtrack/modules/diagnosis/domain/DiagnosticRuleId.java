package com.coldtrack.modules.diagnosis.domain;

public record DiagnosticRuleId(String value) {

    public DiagnosticRuleId {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Diagnostic rule id is required");
        }
        value = value.trim();
    }

    public static DiagnosticRuleId of(String value) {
        return new DiagnosticRuleId(value);
    }
}
