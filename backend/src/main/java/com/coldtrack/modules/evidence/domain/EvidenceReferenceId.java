package com.coldtrack.modules.evidence.domain;

public record EvidenceReferenceId(String value) {

    public EvidenceReferenceId {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Evidence reference id is required");
        }
        value = value.trim();
    }

    public static EvidenceReferenceId of(String value) {
        return new EvidenceReferenceId(value);
    }
}
