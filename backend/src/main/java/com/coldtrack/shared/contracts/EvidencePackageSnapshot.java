package com.coldtrack.shared.contracts;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record EvidencePackageSnapshot(
        UUID packageId,
        UUID tenantId,
        UUID shipmentId,
        int version,
        UUID contractSnapshotId,
        PolicyVersionSet policyVersionSet,
        String manifestChecksum,
        int manifestItemCount,
        Instant sealedAt,
        List<EvidenceManifestItemSnapshot> manifestItems) {

    public EvidencePackageSnapshot {
        manifestItems = List.copyOf(manifestItems);
    }
}
