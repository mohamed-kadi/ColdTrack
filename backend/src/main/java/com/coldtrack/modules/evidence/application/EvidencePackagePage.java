package com.coldtrack.modules.evidence.application;

import java.util.List;
import java.util.UUID;

public record EvidencePackagePage(
        UUID shipmentId,
        int page,
        int size,
        boolean hasNext,
        List<EvidencePackageView> packages) {

    public EvidencePackagePage {
        packages = packages == null ? List.of() : List.copyOf(packages);
    }
}
