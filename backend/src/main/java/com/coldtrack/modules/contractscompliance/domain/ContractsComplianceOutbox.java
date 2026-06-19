package com.coldtrack.modules.contractscompliance.domain;

import com.coldtrack.shared.events.DomainEvent;
import java.util.Collection;

public interface ContractsComplianceOutbox {

    void append(Collection<? extends DomainEvent> events);
}
