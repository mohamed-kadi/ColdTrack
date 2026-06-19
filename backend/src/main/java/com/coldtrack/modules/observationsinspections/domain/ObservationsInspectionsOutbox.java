package com.coldtrack.modules.observationsinspections.domain;

import com.coldtrack.shared.events.DomainEvent;
import java.util.Collection;

public interface ObservationsInspectionsOutbox {

    void append(Collection<? extends DomainEvent> events);
}
