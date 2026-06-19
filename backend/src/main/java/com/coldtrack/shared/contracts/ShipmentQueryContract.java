package com.coldtrack.shared.contracts;

import java.util.UUID;

public interface ShipmentQueryContract {

    boolean exists(UUID tenantId, UUID shipmentId);
}
