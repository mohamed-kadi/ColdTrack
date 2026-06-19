package com.coldtrack.modules.diagnosis.infrastructure.persistence;

import com.coldtrack.modules.diagnosis.application.ProcessedEventRepository;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository("diagnosisProcessedEventRepository")
public class JdbcProcessedEventRepository implements ProcessedEventRepository {

    private final JdbcTemplate jdbcTemplate;

    public JdbcProcessedEventRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public boolean claim(UUID tenantId, String consumerName, UUID eventId, Instant processedAt) {
        if (tenantId == null) {
            throw new IllegalArgumentException("Tenant ID is required");
        }
        if (consumerName == null || consumerName.isBlank()) {
            throw new IllegalArgumentException("Consumer name is required");
        }
        if (eventId == null) {
            throw new IllegalArgumentException("Event ID is required");
        }
        Instant claimedAt = processedAt == null ? Instant.now() : processedAt;

        int rows = jdbcTemplate.update(
                "INSERT INTO diagnosis_processed_events "
                        + "(tenant_id, consumer_name, event_id, processed_at) "
                        + "VALUES (?, ?, ?, ?) "
                        + "ON CONFLICT DO NOTHING",
                tenantId,
                consumerName.trim(),
                eventId,
                Timestamp.from(claimedAt));
        return rows == 1;
    }

    @Override
    public boolean hasProcessed(String consumerName, UUID eventId) {
        if (consumerName == null || consumerName.isBlank()) {
            throw new IllegalArgumentException("Consumer name is required");
        }
        if (eventId == null) {
            throw new IllegalArgumentException("Event ID is required");
        }
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM diagnosis_processed_events WHERE consumer_name = ? AND event_id = ?",
                Integer.class,
                consumerName.trim(),
                eventId);
        return count != null && count > 0;
    }
}
