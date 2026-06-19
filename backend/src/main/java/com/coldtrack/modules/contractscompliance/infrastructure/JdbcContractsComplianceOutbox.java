package com.coldtrack.modules.contractscompliance.infrastructure;

import com.coldtrack.modules.contractscompliance.domain.ContractsComplianceOutbox;
import com.coldtrack.platform.outbox.JdbcOutboxAppender;
import com.coldtrack.shared.events.DomainEvent;
import java.util.Collection;
import org.springframework.stereotype.Component;

@Component
public class JdbcContractsComplianceOutbox implements ContractsComplianceOutbox {

    private static final String TABLE_NAME = "contractscompliance_outbox_events";

    private final JdbcOutboxAppender appender;

    public JdbcContractsComplianceOutbox(JdbcOutboxAppender appender) {
        this.appender = appender;
    }

    @Override
    public void append(Collection<? extends DomainEvent> events) {
        appender.append(TABLE_NAME, events);
    }
}
