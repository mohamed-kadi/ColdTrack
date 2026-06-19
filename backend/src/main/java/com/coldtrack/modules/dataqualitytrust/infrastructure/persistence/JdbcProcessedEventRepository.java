package com.coldtrack.modules.dataqualitytrust.infrastructure.persistence;

import com.coldtrack.modules.dataqualitytrust.application.ProcessedEventRepository;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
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
                "INSERT INTO dataqualitytrust_processed_events "
                        + "(tenant_id, consumer_name, event_id, processed_at) "
                        + "VALUES (?, ?, ?, ?) "
                        + "ON CONFLICT DO NOTHING",
                tenantId,
                consumerName.trim(),
                eventId,
                Timestamp.from(claimedAt));
        return rows == 1;
    }
}
