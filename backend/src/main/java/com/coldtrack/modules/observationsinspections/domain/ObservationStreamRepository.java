package com.coldtrack.modules.observationsinspections.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface ObservationStreamRepository {

    void append(Observation observation);

    Optional<Observation> readById(UUID tenantId, UUID observationId);

    Set<ObservationSourceFactKey> readExistingSourceFactKeys(
            UUID tenantId,
            UUID shipmentId,
            Set<ObservationSourceFactKey> sourceFactKeys);

    List<Observation> readByShipment(
            UUID tenantId,
            UUID shipmentId,
            Instant from,
            Instant to,
            int offset,
            int limit);
}
