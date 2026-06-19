CREATE TABLE dataqualitytrust_quality_assessments (
    assessment_id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    shipment_id UUID NOT NULL,
    import_batch_id UUID NOT NULL,
    policy_version VARCHAR(64) NOT NULL,
    status VARCHAR(32) NOT NULL,
    base_score NUMERIC(8, 6),
    gap_penalty NUMERIC(8, 6),
    unordered_penalty NUMERIC(8, 6),
    confidence_score NUMERIC(8, 6),
    anomaly_counts JSONB,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    evaluated_at TIMESTAMP WITH TIME ZONE,
    CONSTRAINT uq_dataqualitytrust_assessment_tenant
        UNIQUE (assessment_id, tenant_id),
    CONSTRAINT uq_dataqualitytrust_assessment_batch_policy
        UNIQUE (tenant_id, import_batch_id, policy_version),
    CONSTRAINT chk_dataqualitytrust_assessment_policy_version
        CHECK (LENGTH(TRIM(policy_version)) > 0),
    CONSTRAINT chk_dataqualitytrust_assessment_status
        CHECK (status IN ('PENDING', 'COMPLETED')),
    CONSTRAINT chk_dataqualitytrust_assessment_scores
        CHECK (
            (
                status = 'PENDING'
                AND base_score IS NULL
                AND gap_penalty IS NULL
                AND unordered_penalty IS NULL
                AND confidence_score IS NULL
                AND anomaly_counts IS NULL
                AND evaluated_at IS NULL
            )
            OR (
                status = 'COMPLETED'
                AND base_score BETWEEN 0.0 AND 1.0
                AND gap_penalty BETWEEN 0.0 AND 0.5
                AND unordered_penalty BETWEEN 0.0 AND 0.05
                AND confidence_score BETWEEN 0.0 AND 1.0
                AND anomaly_counts IS NOT NULL
                AND evaluated_at IS NOT NULL
            )
        )
);

CREATE INDEX idx_dataqualitytrust_assessments_latest_shipment
    ON dataqualitytrust_quality_assessments (tenant_id, shipment_id, evaluated_at DESC)
    WHERE status = 'COMPLETED';

CREATE TABLE dataqualitytrust_anomalies (
    anomaly_id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    assessment_id UUID NOT NULL,
    anomaly_type VARCHAR(64) NOT NULL,
    affected_reference JSONB NOT NULL,
    explanation TEXT NOT NULL,
    gap_start_at TIMESTAMP WITH TIME ZONE,
    gap_end_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_dataqualitytrust_anomaly_assessment
        FOREIGN KEY (assessment_id, tenant_id)
        REFERENCES dataqualitytrust_quality_assessments (assessment_id, tenant_id),
    CONSTRAINT chk_dataqualitytrust_anomaly_type
        CHECK (
            anomaly_type IN (
                'MISSING_TIMESTAMP',
                'MALFORMED_TIMESTAMP',
                'FUTURE_TIMESTAMP',
                'MISSING_TEMPERATURE',
                'MALFORMED_TEMPERATURE',
                'DUPLICATE_OBSERVATION',
                'UNORDERED_SEQUENCE',
                'MISSING_DATA_GAP'
            )
        ),
    CONSTRAINT chk_dataqualitytrust_anomaly_explanation
        CHECK (LENGTH(TRIM(explanation)) > 0),
    CONSTRAINT chk_dataqualitytrust_anomaly_gap_window
        CHECK (
            (
                anomaly_type = 'MISSING_DATA_GAP'
                AND gap_start_at IS NOT NULL
                AND gap_end_at IS NOT NULL
                AND gap_end_at > gap_start_at
            )
            OR (
                anomaly_type <> 'MISSING_DATA_GAP'
                AND gap_start_at IS NULL
                AND gap_end_at IS NULL
            )
        )
);

CREATE INDEX idx_dataqualitytrust_anomalies_assessment
    ON dataqualitytrust_anomalies (tenant_id, assessment_id, created_at);

CREATE TABLE dataqualitytrust_processed_events (
    tenant_id UUID NOT NULL,
    consumer_name VARCHAR(255) NOT NULL,
    event_id UUID NOT NULL,
    processed_at TIMESTAMP WITH TIME ZONE NOT NULL,
    PRIMARY KEY (consumer_name, event_id),
    CONSTRAINT chk_dataqualitytrust_consumer_name
        CHECK (LENGTH(TRIM(consumer_name)) > 0)
);

CREATE INDEX idx_dataqualitytrust_processed_events_tenant
    ON dataqualitytrust_processed_events (tenant_id, processed_at);

CREATE TABLE dataqualitytrust_outbox_events (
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

CREATE INDEX idx_dataqualitytrust_outbox_unprocessed
    ON dataqualitytrust_outbox_events (recorded_at)
    WHERE processed_at IS NULL;

CREATE FUNCTION dataqualitytrust_reject_immutable_mutation()
RETURNS TRIGGER AS $$
BEGIN
    RAISE EXCEPTION '% is immutable', TG_TABLE_NAME;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_dataqualitytrust_anomalies_immutable
    BEFORE UPDATE OR DELETE ON dataqualitytrust_anomalies
    FOR EACH ROW
    EXECUTE FUNCTION dataqualitytrust_reject_immutable_mutation();

CREATE TRIGGER trg_dataqualitytrust_processed_events_immutable
    BEFORE UPDATE OR DELETE ON dataqualitytrust_processed_events
    FOR EACH ROW
    EXECUTE FUNCTION dataqualitytrust_reject_immutable_mutation();

CREATE FUNCTION dataqualitytrust_guard_assessment_mutation()
RETURNS TRIGGER AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION 'dataqualitytrust_quality_assessments cannot be deleted';
    END IF;

    IF OLD.status = 'COMPLETED' THEN
        RAISE EXCEPTION 'completed quality assessments are immutable';
    END IF;

    IF NEW.assessment_id IS DISTINCT FROM OLD.assessment_id
        OR NEW.tenant_id IS DISTINCT FROM OLD.tenant_id
        OR NEW.shipment_id IS DISTINCT FROM OLD.shipment_id
        OR NEW.import_batch_id IS DISTINCT FROM OLD.import_batch_id
        OR NEW.policy_version IS DISTINCT FROM OLD.policy_version
        OR NEW.created_at IS DISTINCT FROM OLD.created_at
    THEN
        RAISE EXCEPTION 'quality assessment identity and source metadata are immutable';
    END IF;

    IF NOT (OLD.status = 'PENDING' AND NEW.status = 'COMPLETED') THEN
        RAISE EXCEPTION 'invalid quality assessment transition: % -> %', OLD.status, NEW.status;
    END IF;

    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_dataqualitytrust_assessments_guard
    BEFORE UPDATE OR DELETE ON dataqualitytrust_quality_assessments
    FOR EACH ROW
    EXECUTE FUNCTION dataqualitytrust_guard_assessment_mutation();

REVOKE UPDATE, DELETE ON dataqualitytrust_anomalies FROM PUBLIC;
REVOKE UPDATE, DELETE ON dataqualitytrust_processed_events FROM PUBLIC;
REVOKE DELETE ON dataqualitytrust_quality_assessments FROM PUBLIC;
