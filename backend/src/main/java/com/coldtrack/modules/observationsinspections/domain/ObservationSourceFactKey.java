package com.coldtrack.modules.observationsinspections.domain;

import java.time.Instant;
import java.util.UUID;

public record ObservationSourceFactKey(
        UUID tenantId,
        UUID shipmentId,
        Instant occurredAt,
        SourceReference sourceReference) {

    public ObservationSourceFactKey {
        if (tenantId == null || shipmentId == null || occurredAt == null || sourceReference == null) {
            throw new IllegalArgumentException("Source fact key requires tenant, shipment, occurredAt, and source reference");
        }
    }

    public static ObservationSourceFactKey from(Observation observation) {
        if (observation.sourceReference() == null) {
            throw new IllegalArgumentException("Observation has no source reference");
        }
        return new ObservationSourceFactKey(
                observation.tenantId(),
                observation.shipmentId(),
                observation.occurredAt(),
                observation.sourceReference());
    }
}
