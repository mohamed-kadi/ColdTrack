package com.coldtrack.modules.evidence.domain;

import java.util.UUID;

public record EvidencePackageId(UUID value) {

    public EvidencePackageId {
        if (value == null) {
            throw new IllegalArgumentException("Evidence package id is required");
        }
    }

    public static EvidencePackageId newId() {
        return new EvidencePackageId(UUID.randomUUID());
    }

    public static EvidencePackageId of(UUID value) {
        return new EvidencePackageId(value);
    }
}
