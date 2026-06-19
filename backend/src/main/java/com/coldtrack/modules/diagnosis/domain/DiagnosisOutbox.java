package com.coldtrack.modules.diagnosis.domain;

import com.coldtrack.shared.events.DomainEvent;
import java.util.Collection;

public interface DiagnosisOutbox {

    void append(Collection<? extends DomainEvent> events);
}
