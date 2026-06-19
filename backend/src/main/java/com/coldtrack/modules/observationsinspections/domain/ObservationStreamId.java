package com.coldtrack.modules.observationsinspections.domain;

import java.util.UUID;

public record ObservationStreamId(UUID tenantId, UUID shipmentId) {

    public ObservationStreamId {
        if (tenantId == null || shipmentId == null) {
            throw new IllegalArgumentException("Observation stream requires tenant and shipment");
        }
    }
}
