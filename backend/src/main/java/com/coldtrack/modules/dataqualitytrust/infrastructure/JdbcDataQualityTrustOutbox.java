package com.coldtrack.modules.dataqualitytrust.infrastructure;

import com.coldtrack.modules.dataqualitytrust.domain.DataQualityTrustOutbox;
import com.coldtrack.platform.outbox.JdbcOutboxAppender;
import com.coldtrack.shared.events.DomainEvent;
import java.util.Collection;
import org.springframework.stereotype.Component;

@Component
public class JdbcDataQualityTrustOutbox implements DataQualityTrustOutbox {

    private static final String TABLE_NAME = "dataqualitytrust_outbox_events";

    private final JdbcOutboxAppender appender;

    public JdbcDataQualityTrustOutbox(JdbcOutboxAppender appender) {
        this.appender = appender;
    }

    @Override
    public void append(Collection<? extends DomainEvent> events) {
        appender.append(TABLE_NAME, events);
    }
}
