package com.coldtrack.modules.evidence.application;

import com.coldtrack.modules.evidence.domain.EvidenceManifestItem;
import java.time.Instant;
import java.util.UUID;

public record EvidenceManifestItemView(
        UUID manifestItemId,
        int canonicalOrder,
        String canonicalKey,
        String sourceModule,
        String referenceType,
        String referenceId,
        String referenceVersion,
        String contentHash,
        Instant capturedAt) {

    public static EvidenceManifestItemView from(EvidenceManifestItem item, int canonicalOrder) {
        return new EvidenceManifestItemView(
                item.id().value(),
                canonicalOrder,
                item.canonicalKey(),
                item.sourceModule().value(),
                item.referenceType().name(),
                item.referenceId().value(),
                item.referenceVersion() == null ? null : item.referenceVersion().value(),
                item.contentHash().value(),
                item.capturedAt());
    }
}
