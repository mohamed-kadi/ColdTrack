package com.coldtrack.shared.contracts;

import java.util.Optional;
import java.util.UUID;

public interface ShipmentEvidenceQueryContract {

    Optional<ShipmentEvidenceSnapshot> getShipmentEvidence(UUID tenantId, UUID shipmentId);
}
