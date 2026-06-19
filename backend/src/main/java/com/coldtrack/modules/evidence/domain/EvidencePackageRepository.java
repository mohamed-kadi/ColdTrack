package com.coldtrack.modules.evidence.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EvidencePackageRepository {

    void append(EvidencePackage evidencePackage);

    Optional<EvidencePackage> readById(UUID tenantId, EvidencePackageId packageId);

    Optional<EvidencePackage> readLatestForShipment(UUID tenantId, UUID shipmentId);

    List<EvidencePackage> readByShipment(UUID tenantId, UUID shipmentId, int offset, int limit);
}
