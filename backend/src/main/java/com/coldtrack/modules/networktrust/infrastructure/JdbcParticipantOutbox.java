package com.coldtrack.modules.networktrust.infrastructure;

import com.coldtrack.modules.networktrust.domain.ParticipantOutbox;
import com.coldtrack.platform.outbox.JdbcOutboxAppender;
import com.coldtrack.shared.events.DomainEvent;
import java.util.Collection;
import org.springframework.stereotype.Component;

@Component
public class JdbcParticipantOutbox implements ParticipantOutbox {

    private final JdbcOutboxAppender appender;

    public JdbcParticipantOutbox(JdbcOutboxAppender appender) {
        this.appender = appender;
    }

    @Override
    public void append(Collection<? extends DomainEvent> events) {
        appender.append("networktrust_outbox_events", events);
    }
}
