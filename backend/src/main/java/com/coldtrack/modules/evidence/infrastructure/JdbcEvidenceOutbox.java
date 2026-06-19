package com.coldtrack.modules.evidence.infrastructure;

import com.coldtrack.modules.evidence.domain.EvidenceOutbox;
import com.coldtrack.platform.outbox.JdbcOutboxAppender;
import com.coldtrack.shared.events.DomainEvent;
import java.util.Collection;
import org.springframework.stereotype.Component;

@Component
public class JdbcEvidenceOutbox implements EvidenceOutbox {

    private static final String TABLE_NAME = "evidence_outbox_events";

    private final JdbcOutboxAppender appender;

    public JdbcEvidenceOutbox(JdbcOutboxAppender appender) {
        this.appender = appender;
    }

    @Override
    public void append(Collection<? extends DomainEvent> events) {
        appender.append(TABLE_NAME, events);
    }
}
