package com.coldtrack.modules.observationsinspections.application;

import com.coldtrack.modules.observationsinspections.domain.Observation;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record ObservationView(
        UUID observationId,
        UUID shipmentId,
        UUID batchId,
        UUID importRowId,
        String type,
        BigDecimal temperatureCelsius,
        String source,
        String sourceReference,
        Instant occurredAt,
        Instant recordedAt) {

    public static ObservationView from(Observation observation) {
        return new ObservationView(
                observation.id(),
                observation.shipmentId(),
                observation.batchId(),
                observation.importRowId(),
                observation.type().name(),
                observation.temperatureCelsius().value(),
                observation.source().name(),
                observation.sourceReference() == null ? null : observation.sourceReference().value(),
                observation.occurredAt(),
                observation.recordedAt());
    }
}
