CREATE TABLE shipmentcustody_shipments (
    shipment_id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    tracking_reference VARCHAR(255) NOT NULL,
    origin VARCHAR(255) NOT NULL,
    destination VARCHAR(255) NOT NULL,
    status VARCHAR(32) NOT NULL,
    correlation_id UUID NOT NULL,
    last_event_id UUID NOT NULL,
    version INTEGER NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_shipmentcustody_tracking_reference UNIQUE (tenant_id, tracking_reference),
    CONSTRAINT chk_shipmentcustody_status CHECK (status IN ('IN_TRANSIT', 'COMPLETED'))
);

CREATE TABLE shipmentcustody_custody_transfers (
    transfer_id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    shipment_id UUID NOT NULL REFERENCES shipmentcustody_shipments (shipment_id) ON DELETE CASCADE,
    party_participant_id UUID NOT NULL,
    window_start_time TIMESTAMP WITH TIME ZONE NOT NULL,
    window_end_time TIMESTAMP WITH TIME ZONE,
    CONSTRAINT chk_shipmentcustody_window
        CHECK (window_end_time IS NULL OR window_end_time >= window_start_time)
);

CREATE INDEX idx_shipmentcustody_transfers_shipment
    ON shipmentcustody_custody_transfers (tenant_id, shipment_id, window_start_time);

CREATE UNIQUE INDEX uq_shipmentcustody_active_window
    ON shipmentcustody_custody_transfers (shipment_id)
    WHERE window_end_time IS NULL;

CREATE TABLE shipmentcustody_outbox_events (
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

CREATE INDEX idx_shipmentcustody_outbox_unprocessed
    ON shipmentcustody_outbox_events (recorded_at)
    WHERE processed_at IS NULL;
