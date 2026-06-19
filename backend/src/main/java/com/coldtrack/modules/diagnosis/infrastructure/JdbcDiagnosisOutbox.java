package com.coldtrack.modules.diagnosis.infrastructure;

import com.coldtrack.modules.diagnosis.domain.DiagnosisOutbox;
import com.coldtrack.platform.outbox.JdbcOutboxAppender;
import com.coldtrack.shared.events.DomainEvent;
import java.util.Collection;
import org.springframework.stereotype.Component;

@Component
public class JdbcDiagnosisOutbox implements DiagnosisOutbox {

    private static final String TABLE_NAME = "diagnosis_outbox_events";

    private final JdbcOutboxAppender appender;

    public JdbcDiagnosisOutbox(JdbcOutboxAppender appender) {
        this.appender = appender;
    }

    @Override
    public void append(Collection<? extends DomainEvent> events) {
        appender.append(TABLE_NAME, events);
    }
}
