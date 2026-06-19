CREATE TABLE platform_idempotency_keys (
    tenant_id UUID NOT NULL,
    idempotency_key VARCHAR(255) NOT NULL,
    command_type VARCHAR(255) NOT NULL,
    request_hash VARCHAR(64) NOT NULL,
    status VARCHAR(32) NOT NULL,
    response_payload JSONB,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    PRIMARY KEY (tenant_id, idempotency_key),
    CONSTRAINT chk_platform_idempotency_key_not_blank
        CHECK (LENGTH(TRIM(idempotency_key)) > 0),
    CONSTRAINT chk_platform_idempotency_command_type_not_blank
        CHECK (LENGTH(TRIM(command_type)) > 0),
    CONSTRAINT chk_platform_idempotency_request_hash
        CHECK (request_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT chk_platform_idempotency_status
        CHECK (status IN ('IN_PROGRESS', 'COMPLETED', 'FAILED')),
    CONSTRAINT chk_platform_idempotency_completed_response
        CHECK (status <> 'COMPLETED' OR response_payload IS NOT NULL),
    CONSTRAINT chk_platform_idempotency_timestamps
        CHECK (updated_at >= created_at AND expires_at > created_at)
);

CREATE INDEX idx_platform_idempotency_expiry
    ON platform_idempotency_keys (expires_at);

CREATE INDEX idx_platform_idempotency_tenant_command
    ON platform_idempotency_keys (tenant_id, command_type);
