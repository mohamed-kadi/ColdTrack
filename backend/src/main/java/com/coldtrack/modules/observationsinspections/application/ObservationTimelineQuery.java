package com.coldtrack.modules.observationsinspections.application;

import java.time.Instant;
import java.util.UUID;

public interface ObservationTimelineQuery {

    ObservationTimelinePage readByShipment(
            UUID tenantId,
            UUID shipmentId,
            Instant from,
            Instant to,
            int offset,
            int limit);
}
