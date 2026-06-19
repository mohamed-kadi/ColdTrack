package com.coldtrack.platform.outbox;

import com.coldtrack.shared.events.DomainEvent;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Timestamp;
import java.util.Collection;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class JdbcOutboxAppender {

    private static final Set<String> ALLOWED_TABLES = Set.of(
            "networktrust_outbox_events",
            "shipmentcustody_outbox_events",
            "observationsinspections_outbox_events",
            "dataqualitytrust_outbox_events",
            "contractscompliance_outbox_events",
            "evidence_outbox_events",
            "diagnosis_outbox_events");

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public JdbcOutboxAppender(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    public void append(String tableName, Collection<? extends DomainEvent> events) {
        if (!ALLOWED_TABLES.contains(tableName)) {
            throw new IllegalArgumentException("Unsupported outbox table: " + tableName);
        }
        events.forEach(event -> append(tableName, event));
    }

    private void append(String tableName, DomainEvent event) {
        jdbcTemplate.update(
                "INSERT INTO " + tableName + " (id, aggregate_id, event_type, event_version, "
                        + "tenant_id, actor_id, correlation_id, causation_id, payload, occurred_at, recorded_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                event.eventId(),
                event.aggregateId(),
                event.eventType(),
                event.eventVersion(),
                event.tenantId(),
                event.actorId(),
                event.correlationId(),
                event.causationId(),
                toJson(event),
                Timestamp.from(event.occurredAt()),
                Timestamp.from(event.recordedAt()));
    }

    private String toJson(DomainEvent event) {
        try {
            return objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not serialize outbox event " + event.eventType(), exception);
        }
    }
}
