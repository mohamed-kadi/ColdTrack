package com.coldtrack.modules.dataqualitytrust.domain;

import com.coldtrack.shared.events.DomainEvent;
import java.util.Collection;

public interface DataQualityTrustOutbox {

    void append(Collection<? extends DomainEvent> events);
}
