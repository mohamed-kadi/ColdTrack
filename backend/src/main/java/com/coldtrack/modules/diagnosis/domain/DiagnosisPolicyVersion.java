package com.coldtrack.modules.diagnosis.domain;

public enum DiagnosisPolicyVersion {
    DIAGNOSIS_POLICY_V1,
    DIAGNOSIS_POLICY_V2;

    public static DiagnosisPolicyVersion from(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Diagnosis policy version is required");
        }
        String normalized = value.trim();
        try {
            return DiagnosisPolicyVersion.valueOf(normalized);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Unsupported diagnosis policy version: " + normalized, exception);
        }
    }
}
