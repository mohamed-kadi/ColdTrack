package com.coldtrack.shared.contracts;

import java.util.Optional;
import java.util.UUID;

public interface EvidencePackageQueryContract {

    Optional<EvidencePackageSnapshot> getEvidencePackage(UUID tenantId, UUID packageId);
}
