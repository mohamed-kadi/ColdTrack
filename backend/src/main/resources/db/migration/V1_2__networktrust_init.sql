CREATE TABLE networktrust_hubs (
    hub_id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL UNIQUE,
    name VARCHAR(255) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE networktrust_participants (
    participant_id UUID PRIMARY KEY,
    hub_id UUID NOT NULL REFERENCES networktrust_hubs (hub_id),
    tenant_id UUID NOT NULL,
    name VARCHAR(255) NOT NULL,
    role VARCHAR(32) NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    version INTEGER NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT chk_networktrust_participant_role CHECK (role IN ('RETAILER', 'SUPPLIER', 'CARRIER'))
);

CREATE INDEX idx_networktrust_participants_tenant_role
    ON networktrust_participants (tenant_id, role);

CREATE TABLE networktrust_outbox_events (
    id UUID PRIMARY KEY,
    aggregate_id UUID NOT NULL,
    event_type VARCHAR(255) NOT NULL,
    event_version INTEGER NOT NULL,
    tenant_id UUID NOT NULL,
    actor_id UUID NOT NULL,
    correlation_id UUID NOT NULL,
    causation_id UUID,
    payload TEXT NOT NULL,
    occurred_at TIMESTAMP WITH TIME ZONE NOT NULL,
    recorded_at TIMESTAMP WITH TIME ZONE NOT NULL,
    processed_at TIMESTAMP WITH TIME ZONE
);

CREATE INDEX idx_networktrust_outbox_unprocessed
    ON networktrust_outbox_events (recorded_at)
    WHERE processed_at IS NULL;

INSERT INTO networktrust_hubs (hub_id, tenant_id, name, created_at)
VALUES (
    '00000000-0000-0000-0000-000000000201',
    '00000000-0000-0000-0000-000000000001',
    'ColdTrack Demo Network',
    CURRENT_TIMESTAMP
);
