package com.coldtrack.modules.shipmentcustody.infrastructure;

import com.coldtrack.modules.shipmentcustody.domain.ShipmentOutbox;
import com.coldtrack.platform.outbox.JdbcOutboxAppender;
import com.coldtrack.shared.events.DomainEvent;
import java.util.Collection;
import org.springframework.stereotype.Component;

@Component
public class JdbcShipmentOutbox implements ShipmentOutbox {

    private final JdbcOutboxAppender appender;

    public JdbcShipmentOutbox(JdbcOutboxAppender appender) {
        this.appender = appender;
    }

    @Override
    public void append(Collection<? extends DomainEvent> events) {
        appender.append("shipmentcustody_outbox_events", events);
    }
}
