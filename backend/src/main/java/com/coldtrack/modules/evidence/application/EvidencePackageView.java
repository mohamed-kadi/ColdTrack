package com.coldtrack.modules.evidence.application;

import com.coldtrack.modules.evidence.domain.EvidencePackage;
import com.coldtrack.shared.contracts.PolicyVersionSet;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

public record EvidencePackageView(
        UUID packageId,
        UUID shipmentId,
        int version,
        UUID contractSnapshotId,
        PolicyVersionSet policyVersionSet,
        String manifestChecksum,
        int manifestItemCount,
        Instant sealedAt,
        List<EvidenceManifestItemView> manifestItems) {

    public EvidencePackageView {
        manifestItems = manifestItems == null ? List.of() : List.copyOf(manifestItems);
    }

    public static EvidencePackageView from(EvidencePackage evidencePackage) {
        List<EvidenceManifestItemView> items = IntStream.range(0, evidencePackage.manifestItems().size())
                .mapToObj(index -> EvidenceManifestItemView.from(evidencePackage.manifestItems().get(index), index + 1))
                .toList();
        return new EvidencePackageView(
                evidencePackage.id().value(),
                evidencePackage.shipmentId(),
                evidencePackage.version().value(),
                evidencePackage.contractSnapshotId(),
                evidencePackage.policyVersionSet(),
                evidencePackage.checksum().value(),
                evidencePackage.manifestItems().size(),
                evidencePackage.sealedAt(),
                items);
    }
}
