CREATE TABLE observationsinspections_import_batches (
    batch_id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    shipment_id UUID NOT NULL,
    idempotency_key VARCHAR(255) NOT NULL,
    raw_file_checksum VARCHAR(64) NOT NULL,
    status VARCHAR(32) NOT NULL,
    total_row_count INTEGER NOT NULL DEFAULT 0,
    normalized_row_count INTEGER NOT NULL DEFAULT 0,
    rejected_row_count INTEGER NOT NULL DEFAULT 0,
    duplicate_row_count INTEGER NOT NULL DEFAULT 0,
    correlation_id UUID NOT NULL,
    actor_id UUID NOT NULL,
    received_at TIMESTAMP WITH TIME ZONE NOT NULL,
    completed_at TIMESTAMP WITH TIME ZONE,
    CONSTRAINT uq_observationsinspections_batch_tenant UNIQUE (batch_id, tenant_id),
    CONSTRAINT uq_observationsinspections_batch_idempotency
        UNIQUE (tenant_id, idempotency_key),
    CONSTRAINT chk_observationsinspections_batch_checksum
        CHECK (raw_file_checksum ~ '^[0-9a-f]{64}$'),
    CONSTRAINT chk_observationsinspections_batch_status
        CHECK (status IN ('RECEIVED', 'PROCESSING', 'COMPLETED', 'REJECTED')),
    CONSTRAINT chk_observationsinspections_batch_counts_non_negative
        CHECK (
            total_row_count >= 0
            AND normalized_row_count >= 0
            AND rejected_row_count >= 0
            AND duplicate_row_count >= 0
        ),
    CONSTRAINT chk_observationsinspections_batch_counts_consistent
        CHECK (
            normalized_row_count + rejected_row_count + duplicate_row_count
                <= total_row_count
            AND (
                status <> 'COMPLETED'
                OR normalized_row_count + rejected_row_count + duplicate_row_count
                    = total_row_count
            )
        ),
    CONSTRAINT chk_observationsinspections_batch_completion_time
        CHECK (
            (status IN ('COMPLETED', 'REJECTED') AND completed_at IS NOT NULL)
            OR (status IN ('RECEIVED', 'PROCESSING') AND completed_at IS NULL)
        )
);

CREATE INDEX idx_observationsinspections_batches_tenant_shipment
    ON observationsinspections_import_batches (tenant_id, shipment_id, received_at DESC);

CREATE TABLE observationsinspections_import_rows (
    import_row_id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    batch_id UUID NOT NULL,
    row_number INTEGER NOT NULL,
    raw_content TEXT NOT NULL,
    occurred_at_raw TEXT,
    temperature_c_raw TEXT,
    source_reference TEXT,
    outcome VARCHAR(32) NOT NULL,
    rejection_reason VARCHAR(64),
    observation_id UUID,
    CONSTRAINT uq_observationsinspections_row_tenant_batch
        UNIQUE (import_row_id, tenant_id, batch_id),
    CONSTRAINT uq_observationsinspections_row_number
        UNIQUE (batch_id, row_number),
    CONSTRAINT fk_observationsinspections_row_batch
        FOREIGN KEY (batch_id, tenant_id)
        REFERENCES observationsinspections_import_batches (batch_id, tenant_id),
    CONSTRAINT chk_observationsinspections_row_number
        CHECK (row_number > 0),
    CONSTRAINT chk_observationsinspections_row_outcome
        CHECK (outcome IN ('NORMALIZED', 'REJECTED', 'DUPLICATE')),
    CONSTRAINT chk_observationsinspections_row_terminal_outcome
        CHECK (
            (
                outcome = 'NORMALIZED'
                AND observation_id IS NOT NULL
                AND rejection_reason IS NULL
            )
            OR (
                outcome = 'REJECTED'
                AND observation_id IS NULL
                AND rejection_reason IS NOT NULL
            )
            OR (
                outcome = 'DUPLICATE'
                AND observation_id IS NULL
                AND rejection_reason IS NULL
            )
        )
);

CREATE INDEX idx_observationsinspections_rows_tenant_batch
    ON observationsinspections_import_rows (tenant_id, batch_id, row_number);

CREATE TABLE observationsinspections_observations (
    observation_id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    shipment_id UUID NOT NULL,
    batch_id UUID NOT NULL,
    import_row_id UUID NOT NULL,
    type VARCHAR(32) NOT NULL,
    payload JSONB NOT NULL,
    temperature_c NUMERIC NOT NULL,
    source VARCHAR(32) NOT NULL,
    source_reference TEXT,
    occurred_at TIMESTAMP WITH TIME ZONE NOT NULL,
    recorded_at TIMESTAMP WITH TIME ZONE NOT NULL,
    superseded_observation_id UUID,
    CONSTRAINT uq_observationsinspections_observation_tenant
        UNIQUE (observation_id, tenant_id),
    CONSTRAINT uq_observationsinspections_observation_tenant_batch
        UNIQUE (observation_id, tenant_id, batch_id),
    CONSTRAINT uq_observationsinspections_observation_import_row
        UNIQUE (import_row_id),
    CONSTRAINT fk_observationsinspections_observation_batch
        FOREIGN KEY (batch_id, tenant_id)
        REFERENCES observationsinspections_import_batches (batch_id, tenant_id),
    CONSTRAINT fk_observationsinspections_observation_row
        FOREIGN KEY (import_row_id, tenant_id, batch_id)
        REFERENCES observationsinspections_import_rows (import_row_id, tenant_id, batch_id)
        DEFERRABLE INITIALLY DEFERRED,
    CONSTRAINT fk_observationsinspections_superseded_observation
        FOREIGN KEY (superseded_observation_id, tenant_id)
        REFERENCES observationsinspections_observations (observation_id, tenant_id),
    CONSTRAINT chk_observationsinspections_observation_type
        CHECK (type = 'TEMPERATURE'),
    CONSTRAINT chk_observationsinspections_observation_source
        CHECK (source = 'CSV_IMPORT')
);

ALTER TABLE observationsinspections_import_rows
    ADD CONSTRAINT fk_observationsinspections_row_observation
    FOREIGN KEY (observation_id, tenant_id, batch_id)
    REFERENCES observationsinspections_observations (observation_id, tenant_id, batch_id)
    DEFERRABLE INITIALLY DEFERRED;

CREATE INDEX idx_observationsinspections_observations_shipment_time
    ON observationsinspections_observations (tenant_id, shipment_id, occurred_at DESC);

CREATE INDEX idx_observationsinspections_observations_tenant_batch
    ON observationsinspections_observations (tenant_id, batch_id);

CREATE UNIQUE INDEX uq_observationsinspections_observation_source_fact
    ON observationsinspections_observations (
        tenant_id,
        shipment_id,
        occurred_at,
        source_reference
    )
    WHERE source_reference IS NOT NULL;

CREATE TABLE observationsinspections_outbox_events (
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

CREATE INDEX idx_observationsinspections_outbox_unprocessed
    ON observationsinspections_outbox_events (recorded_at)
    WHERE processed_at IS NULL;

CREATE FUNCTION observationsinspections_reject_immutable_mutation()
RETURNS TRIGGER AS $$
BEGIN
    RAISE EXCEPTION '% is append-only', TG_TABLE_NAME;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_observationsinspections_rows_immutable
    BEFORE UPDATE OR DELETE ON observationsinspections_import_rows
    FOR EACH ROW
    EXECUTE FUNCTION observationsinspections_reject_immutable_mutation();

CREATE TRIGGER trg_observationsinspections_observations_immutable
    BEFORE UPDATE OR DELETE ON observationsinspections_observations
    FOR EACH ROW
    EXECUTE FUNCTION observationsinspections_reject_immutable_mutation();

CREATE FUNCTION observationsinspections_guard_batch_mutation()
RETURNS TRIGGER AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION 'observationsinspections_import_batches cannot be deleted';
    END IF;

    IF OLD.status IN ('COMPLETED', 'REJECTED') THEN
        RAISE EXCEPTION 'terminal observation import batches are immutable';
    END IF;

    IF NEW.batch_id IS DISTINCT FROM OLD.batch_id
        OR NEW.tenant_id IS DISTINCT FROM OLD.tenant_id
        OR NEW.shipment_id IS DISTINCT FROM OLD.shipment_id
        OR NEW.idempotency_key IS DISTINCT FROM OLD.idempotency_key
        OR NEW.raw_file_checksum IS DISTINCT FROM OLD.raw_file_checksum
        OR NEW.correlation_id IS DISTINCT FROM OLD.correlation_id
        OR NEW.actor_id IS DISTINCT FROM OLD.actor_id
        OR NEW.received_at IS DISTINCT FROM OLD.received_at
    THEN
        RAISE EXCEPTION 'observation import batch identity and source metadata are immutable';
    END IF;

    IF NOT (
        (OLD.status = 'RECEIVED' AND NEW.status IN ('PROCESSING', 'REJECTED'))
        OR (OLD.status = 'PROCESSING' AND NEW.status IN ('PROCESSING', 'COMPLETED', 'REJECTED'))
    ) THEN
        RAISE EXCEPTION 'invalid observation import batch transition: % -> %', OLD.status, NEW.status;
    END IF;

    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_observationsinspections_batches_guard
    BEFORE UPDATE OR DELETE ON observationsinspections_import_batches
    FOR EACH ROW
    EXECUTE FUNCTION observationsinspections_guard_batch_mutation();

REVOKE UPDATE, DELETE ON observationsinspections_import_rows FROM PUBLIC;
REVOKE UPDATE, DELETE ON observationsinspections_observations FROM PUBLIC;
REVOKE DELETE ON observationsinspections_import_batches FROM PUBLIC;
