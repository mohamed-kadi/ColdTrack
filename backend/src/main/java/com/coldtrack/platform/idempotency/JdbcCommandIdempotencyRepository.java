package com.coldtrack.platform.idempotency;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcCommandIdempotencyRepository implements CommandIdempotencyRepository {

    private final JdbcTemplate jdbcTemplate;

    public JdbcCommandIdempotencyRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public boolean claim(
            UUID tenantId,
            IdempotencyKey idempotencyKey,
            String commandType,
            String requestHash,
            Instant now,
            Instant expiresAt) {
        int rows = jdbcTemplate.update(
                "INSERT INTO platform_idempotency_keys "
                        + "(tenant_id, idempotency_key, command_type, request_hash, status, "
                        + "created_at, updated_at, expires_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?) "
                        + "ON CONFLICT DO NOTHING",
                tenantId,
                idempotencyKey.value(),
                commandType,
                requestHash,
                CommandIdempotencyStatus.IN_PROGRESS.name(),
                Timestamp.from(now),
                Timestamp.from(now),
                Timestamp.from(expiresAt));
        return rows == 1;
    }

    @Override
    public Optional<CommandIdempotencyRecord> find(UUID tenantId, IdempotencyKey idempotencyKey) {
        return jdbcTemplate.query(
                        "SELECT tenant_id, idempotency_key, command_type, request_hash, status, "
                                + "response_payload::text AS response_payload, created_at, updated_at, expires_at "
                                + "FROM platform_idempotency_keys "
                                + "WHERE tenant_id = ? AND idempotency_key = ?",
                        (resultSet, rowNum) -> map(resultSet),
                        tenantId,
                        idempotencyKey.value())
                .stream()
                .findFirst();
    }

    @Override
    public void complete(UUID tenantId, IdempotencyKey idempotencyKey, String responsePayload, Instant now) {
        jdbcTemplate.update(
                "UPDATE platform_idempotency_keys "
                        + "SET status = ?, response_payload = ?::jsonb, updated_at = ? "
                        + "WHERE tenant_id = ? AND idempotency_key = ?",
                CommandIdempotencyStatus.COMPLETED.name(),
                responsePayload,
                Timestamp.from(now),
                tenantId,
                idempotencyKey.value());
    }

    @Override
    public void fail(UUID tenantId, IdempotencyKey idempotencyKey, String responsePayload, Instant now) {
        jdbcTemplate.update(
                "UPDATE platform_idempotency_keys "
                        + "SET status = ?, response_payload = ?::jsonb, updated_at = ? "
                        + "WHERE tenant_id = ? AND idempotency_key = ?",
                CommandIdempotencyStatus.FAILED.name(),
                responsePayload,
                Timestamp.from(now),
                tenantId,
                idempotencyKey.value());
    }

    @Override
    public int deleteExpired(UUID tenantId, IdempotencyKey idempotencyKey, Instant now) {
        return jdbcTemplate.update(
                "DELETE FROM platform_idempotency_keys "
                        + "WHERE tenant_id = ? AND idempotency_key = ? AND expires_at <= ?",
                tenantId,
                idempotencyKey.value(),
                Timestamp.from(now));
    }

    private CommandIdempotencyRecord map(ResultSet resultSet) throws SQLException {
        return new CommandIdempotencyRecord(
                resultSet.getObject("tenant_id", UUID.class),
                IdempotencyKey.of(resultSet.getString("idempotency_key")),
                resultSet.getString("command_type"),
                resultSet.getString("request_hash"),
                CommandIdempotencyStatus.valueOf(resultSet.getString("status")),
                resultSet.getString("response_payload"),
                resultSet.getTimestamp("created_at").toInstant(),
                resultSet.getTimestamp("updated_at").toInstant(),
                resultSet.getTimestamp("expires_at").toInstant());
    }
}
