package com.coldtrack.modules.networktrust.domain;

import com.coldtrack.shared.events.DomainEvent;
import java.util.Collection;

public interface ParticipantOutbox {

    void append(Collection<? extends DomainEvent> events);
}
