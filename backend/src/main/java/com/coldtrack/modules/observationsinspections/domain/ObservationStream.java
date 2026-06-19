package com.coldtrack.modules.observationsinspections.domain;

import com.coldtrack.modules.observationsinspections.domain.events.ObservationRecorded;
import com.coldtrack.shared.events.DomainEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class ObservationStream {

    private final ObservationStreamId id;
    private final List<DomainEvent> domainEvents = new ArrayList<>();

    private ObservationStream(ObservationStreamId id) {
        this.id = id;
    }

    public static ObservationStream forShipment(UUID tenantId, UUID shipmentId) {
        return new ObservationStream(new ObservationStreamId(tenantId, shipmentId));
    }

    public Observation append(Observation observation, UUID actorId, UUID correlationId, UUID causationId) {
        if (observation == null) {
            throw new IllegalArgumentException("Observation is required");
        }
        if (!id.tenantId().equals(observation.tenantId()) || !id.shipmentId().equals(observation.shipmentId())) {
            throw new IllegalArgumentException("Observation must belong to the stream tenant and shipment");
        }
        if (observation.type() != ObservationType.TEMPERATURE) {
            throw new IllegalArgumentException("Only temperature observations can be appended in Sprint 2");
        }
        if (observation.source() != ObservationSource.CSV_IMPORT) {
            throw new IllegalArgumentException("Only CSV import observations can be appended in Sprint 2");
        }
        domainEvents.add(ObservationRecorded.now(observation, actorId, correlationId, causationId));
        return observation;
    }

    public List<DomainEvent> pullDomainEvents() {
        List<DomainEvent> events = List.copyOf(domainEvents);
        domainEvents.clear();
        return events;
    }

    public ObservationStreamId id() {
        return id;
    }
}
