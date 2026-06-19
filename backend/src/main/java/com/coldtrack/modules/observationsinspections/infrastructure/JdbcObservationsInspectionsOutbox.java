package com.coldtrack.modules.observationsinspections.infrastructure;

import com.coldtrack.modules.observationsinspections.domain.ObservationsInspectionsOutbox;
import com.coldtrack.platform.outbox.JdbcOutboxAppender;
import com.coldtrack.shared.events.DomainEvent;
import java.util.Collection;
import org.springframework.stereotype.Component;

@Component
public class JdbcObservationsInspectionsOutbox implements ObservationsInspectionsOutbox {

    private static final String TABLE_NAME = "observationsinspections_outbox_events";

    private final JdbcOutboxAppender appender;

    public JdbcObservationsInspectionsOutbox(JdbcOutboxAppender appender) {
        this.appender = appender;
    }

    @Override
    public void append(Collection<? extends DomainEvent> events) {
        appender.append(TABLE_NAME, events);
    }
}
