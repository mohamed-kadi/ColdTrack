package com.coldtrack.platform.outbox;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@ConditionalOnProperty(name = "coldtrack.outbox.relay.enabled", havingValue = "true", matchIfMissing = true)
public class OutboxRelayScheduler {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelayScheduler.class);
    private static final List<String> OUTBOX_TABLES = List.of(
            "platform_outbox_events",
            "networktrust_outbox_events",
            "shipmentcustody_outbox_events",
            "observationsinspections_outbox_events",
            "dataqualitytrust_outbox_events",
            "contractscompliance_outbox_events",
            "evidence_outbox_events",
            "diagnosis_outbox_events");

    private final JdbcTemplate jdbcTemplate;
    private final ApplicationEventPublisher eventPublisher;

    public OutboxRelayScheduler(JdbcTemplate jdbcTemplate, ApplicationEventPublisher eventPublisher) {
        this.jdbcTemplate = jdbcTemplate;
        this.eventPublisher = eventPublisher;
    }

    @Scheduled(fixedDelayString = "${coldtrack.outbox.relay.fixed-delay-ms:5000}")
    @Transactional
    public void processOutboxEvents() {
        OUTBOX_TABLES.forEach(this::relayTable);
    }

    private void relayTable(String tableName) {
        List<RelayedOutboxEvent> events = jdbcTemplate.query(
                "SELECT id, aggregate_id, event_type, event_version, tenant_id, actor_id, "
                        + "correlation_id, causation_id, payload, occurred_at, recorded_at "
                        + "FROM " + tableName + " WHERE processed_at IS NULL "
                        + "ORDER BY recorded_at ASC LIMIT 100 FOR UPDATE SKIP LOCKED",
                (resultSet, rowNum) -> map(tableName, resultSet));

        for (RelayedOutboxEvent event : events) {
            eventPublisher.publishEvent(event);
            jdbcTemplate.update(
                    "UPDATE " + tableName + " SET processed_at = ? WHERE id = ?",
                    Timestamp.from(Instant.now()),
                    event.eventId());
            log.debug("Relayed {} event {}", event.eventType(), event.eventId());
        }
    }

    private RelayedOutboxEvent map(String tableName, ResultSet resultSet) throws SQLException {
        return new RelayedOutboxEvent(
                tableName,
                resultSet.getObject("id", UUID.class),
                resultSet.getObject("aggregate_id", UUID.class),
                resultSet.getString("event_type"),
                resultSet.getInt("event_version"),
                resultSet.getObject("tenant_id", UUID.class),
                resultSet.getObject("actor_id", UUID.class),
                resultSet.getObject("correlation_id", UUID.class),
                resultSet.getObject("causation_id", UUID.class),
                resultSet.getString("payload"),
                resultSet.getTimestamp("occurred_at").toInstant(),
                resultSet.getTimestamp("recorded_at").toInstant());
    }
}
