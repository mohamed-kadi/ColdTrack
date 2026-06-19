package com.coldtrack.modules.evidence.domain;

import java.time.Instant;
import java.util.Objects;

public final class EvidenceManifestItem {

    private final EvidenceManifestItemId id;
    private final EvidenceSourceModule sourceModule;
    private final EvidenceReferenceType referenceType;
    private final EvidenceReferenceId referenceId;
    private final EvidenceReferenceVersion referenceVersion;
    private final EvidenceContentHash contentHash;
    private final Instant capturedAt;

    public EvidenceManifestItem(
            EvidenceManifestItemId id,
            EvidenceSourceModule sourceModule,
            EvidenceReferenceType referenceType,
            EvidenceReferenceId referenceId,
            EvidenceReferenceVersion referenceVersion,
            EvidenceContentHash contentHash,
            Instant capturedAt) {
        this.id = requireValue(id, "Evidence manifest item id");
        this.sourceModule = requireValue(sourceModule, "Evidence source module");
        this.referenceType = requireValue(referenceType, "Evidence reference type");
        this.referenceId = requireValue(referenceId, "Evidence reference id");
        this.referenceVersion = referenceVersion;
        this.contentHash = requireValue(contentHash, "Evidence content hash");
        this.capturedAt = requireValue(capturedAt, "Evidence captured timestamp");
    }

    public static EvidenceManifestItem referenced(
            EvidenceSourceModule sourceModule,
            EvidenceReferenceType referenceType,
            EvidenceReferenceId referenceId,
            EvidenceReferenceVersion referenceVersion,
            EvidenceContentHash contentHash,
            Instant capturedAt) {
        return new EvidenceManifestItem(
                EvidenceManifestItemId.newId(),
                sourceModule,
                referenceType,
                referenceId,
                referenceVersion,
                contentHash,
                capturedAt);
    }

    public EvidenceManifestItemId id() {
        return id;
    }

    public EvidenceSourceModule sourceModule() {
        return sourceModule;
    }

    public EvidenceReferenceType referenceType() {
        return referenceType;
    }

    public EvidenceReferenceId referenceId() {
        return referenceId;
    }

    public EvidenceReferenceVersion referenceVersion() {
        return referenceVersion;
    }

    public EvidenceContentHash contentHash() {
        return contentHash;
    }

    public Instant capturedAt() {
        return capturedAt;
    }

    public String canonicalKey() {
        return sourceModule.value()
                + "|"
                + referenceType.name()
                + "|"
                + referenceId.value()
                + "|"
                + (referenceVersion == null ? "" : referenceVersion.value());
    }

    private static <T> T requireValue(T value, String field) {
        return Objects.requireNonNull(value, field + " is required");
    }
}
