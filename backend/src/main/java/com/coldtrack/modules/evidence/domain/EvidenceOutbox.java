package com.coldtrack.modules.evidence.domain;

import com.coldtrack.shared.events.DomainEvent;
import java.util.Collection;

public interface EvidenceOutbox {

    void append(Collection<? extends DomainEvent> events);
}
