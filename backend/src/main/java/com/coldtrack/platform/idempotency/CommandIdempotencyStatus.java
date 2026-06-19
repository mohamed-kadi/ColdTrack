package com.coldtrack.platform.idempotency;

public enum CommandIdempotencyStatus {
    IN_PROGRESS,
    COMPLETED,
    FAILED
}
