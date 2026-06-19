package com.coldtrack.platform.idempotency;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface CommandIdempotencyRepository {

    boolean claim(
            UUID tenantId,
            IdempotencyKey idempotencyKey,
            String commandType,
            String requestHash,
            Instant now,
            Instant expiresAt);

    Optional<CommandIdempotencyRecord> find(UUID tenantId, IdempotencyKey idempotencyKey);

    void complete(UUID tenantId, IdempotencyKey idempotencyKey, String responsePayload, Instant now);

    void fail(UUID tenantId, IdempotencyKey idempotencyKey, String responsePayload, Instant now);

    int deleteExpired(UUID tenantId, IdempotencyKey idempotencyKey, Instant now);
}
