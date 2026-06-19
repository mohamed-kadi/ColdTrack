package com.coldtrack.modules.shipmentcustody.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ShipmentRepository {

    Shipment save(Shipment shipment);

    Optional<Shipment> findById(UUID tenantId, UUID shipmentId);

    boolean exists(UUID tenantId, UUID shipmentId);

    List<Shipment> findAll(UUID tenantId);
}
