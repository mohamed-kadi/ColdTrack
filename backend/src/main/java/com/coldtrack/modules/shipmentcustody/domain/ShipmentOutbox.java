package com.coldtrack.modules.shipmentcustody.domain;

import com.coldtrack.shared.events.DomainEvent;
import java.util.Collection;

public interface ShipmentOutbox {

    void append(Collection<? extends DomainEvent> events);
}
