package com.coldtrack.shared.contracts;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ShipmentEvidenceSnapshot(
        UUID shipmentId,
        UUID tenantId,
        String shipmentReference,
        String status,
        Instant createdAt,
        Instant plannedPickupAt,
        Instant plannedDeliveryAt,
        Instant actualPickupAt,
        Instant actualDeliveryAt,
        List<CustodyWindowSnapshot> custodyWindows) {

    public ShipmentEvidenceSnapshot {
        custodyWindows = List.copyOf(custodyWindows);
    }
}
