package com.coldtrack.modules.diagnosis.domain;

import com.coldtrack.shared.contracts.EvidenceManifestItemSnapshot;
import java.util.Objects;
import java.util.UUID;

public record DiagnosticEvidenceReference(
        String sourceModule,
        String referenceType,
        String referenceId,
        String referenceVersion,
        String contentHash) {

    public DiagnosticEvidenceReference {
        sourceModule = requireText(sourceModule, "Evidence source module");
        referenceType = requireText(referenceType, "Evidence reference type");
        referenceId = requireText(referenceId, "Evidence reference id");
        referenceVersion = referenceVersion == null || referenceVersion.isBlank() ? null : referenceVersion.trim();
        contentHash = requireText(contentHash, "Evidence content hash");
    }

    public static DiagnosticEvidenceReference from(EvidenceManifestItemSnapshot item) {
        Objects.requireNonNull(item, "Evidence manifest item is required");
        return new DiagnosticEvidenceReference(
                item.sourceModule(),
                item.referenceType(),
                item.referenceId(),
                item.referenceVersion(),
                item.contentHash());
    }

    public static DiagnosticEvidenceReference evidencePackage(
            UUID packageId,
            int packageVersion,
            String manifestChecksum) {
        return new DiagnosticEvidenceReference(
                "evidence",
                "EVIDENCE_PACKAGE",
                requireValue(packageId, "Evidence package id").toString(),
                Integer.toString(packageVersion),
                requireText(manifestChecksum, "Evidence package checksum"));
    }

    public String canonicalKey() {
        return sourceModule + "|" + referenceType + "|" + (referenceVersion == null ? "" : referenceVersion)
                + "|" + referenceId + "|" + contentHash;
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value.trim();
    }

    private static <T> T requireValue(T value, String field) {
        if (value == null) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value;
    }
}
