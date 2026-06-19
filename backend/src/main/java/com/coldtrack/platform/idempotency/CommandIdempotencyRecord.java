package com.coldtrack.platform.idempotency;

import java.time.Instant;
import java.util.UUID;

public record CommandIdempotencyRecord(
        UUID tenantId,
        IdempotencyKey idempotencyKey,
        String commandType,
        String requestHash,
        CommandIdempotencyStatus status,
        String responsePayload,
        Instant createdAt,
        Instant updatedAt,
        Instant expiresAt) {

    public CommandIdempotencyRecord {
        if (tenantId == null) {
            throw new IllegalArgumentException("Tenant ID is required");
        }
        if (idempotencyKey == null) {
            throw new IllegalArgumentException("Idempotency key is required");
        }
        if (commandType == null || commandType.isBlank()) {
            throw new IllegalArgumentException("Command type is required");
        }
        if (requestHash == null || !requestHash.matches("^[0-9a-f]{64}$")) {
            throw new IllegalArgumentException("Request hash must be a SHA-256 lowercase hex value");
        }
        if (status == null) {
            throw new IllegalArgumentException("Idempotency status is required");
        }
        if (status == CommandIdempotencyStatus.COMPLETED && responsePayload == null) {
            throw new IllegalArgumentException("Completed idempotency records require a response payload");
        }
        if (createdAt == null || updatedAt == null || expiresAt == null) {
            throw new IllegalArgumentException("Idempotency timestamps are required");
        }
    }
}
