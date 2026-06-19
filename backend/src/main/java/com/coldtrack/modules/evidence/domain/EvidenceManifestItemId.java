package com.coldtrack.modules.evidence.domain;

import java.util.UUID;

public record EvidenceManifestItemId(UUID value) {

    public EvidenceManifestItemId {
        if (value == null) {
            throw new IllegalArgumentException("Evidence manifest item id is required");
        }
    }

    public static EvidenceManifestItemId newId() {
        return new EvidenceManifestItemId(UUID.randomUUID());
    }

    public static EvidenceManifestItemId of(UUID value) {
        return new EvidenceManifestItemId(value);
    }
}
