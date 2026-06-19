package com.coldtrack.modules.observationsinspections.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ObservationTimelinePage(
        UUID shipmentId,
        Instant from,
        Instant to,
        int page,
        int size,
        long totalCount,
        boolean hasNext,
        List<ObservationView> observations) {

    public ObservationTimelinePage {
        observations = observations == null ? List.of() : List.copyOf(observations);
    }
}
