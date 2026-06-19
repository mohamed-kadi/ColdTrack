package com.coldtrack.shared.contracts;

import java.util.Objects;

public record PolicyVersionSet(
        int contractSnapshotVersion,
        String qualityPolicyVersion,
        String evidenceManifestPolicyVersion,
        String diagnosisPolicyVersion) {

    public PolicyVersionSet {
        if (contractSnapshotVersion <= 0) {
            throw new IllegalArgumentException("contractSnapshotVersion must be positive");
        }
        qualityPolicyVersion = requireNonBlank(qualityPolicyVersion, "qualityPolicyVersion");
        evidenceManifestPolicyVersion = requireNonBlank(evidenceManifestPolicyVersion, "evidenceManifestPolicyVersion");
        diagnosisPolicyVersion = requireNonBlank(diagnosisPolicyVersion, "diagnosisPolicyVersion");
    }

    private static String requireNonBlank(String value, String fieldName) {
        Objects.requireNonNull(value, fieldName + " is required");
        if (value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " must not be blank");
        }
        return value;
    }
}
