package com.coldtrack.modules.evidence.domain;

public record EvidenceReferenceVersion(String value) {

    public EvidenceReferenceVersion {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Evidence reference version must not be blank");
        }
        value = value.trim();
    }

    public static EvidenceReferenceVersion of(String value) {
        return new EvidenceReferenceVersion(value);
    }

    public static EvidenceReferenceVersion ofNullable(String value) {
        return value == null || value.isBlank() ? null : new EvidenceReferenceVersion(value);
    }
}
