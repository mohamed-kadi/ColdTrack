CREATE TABLE diagnosis_diagnostic_runs (
    run_id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    shipment_id UUID NOT NULL,
    evidence_package_id UUID NOT NULL,
    contract_snapshot_id UUID NOT NULL,
    contract_snapshot_version INTEGER NOT NULL,
    quality_policy_version VARCHAR(64) NOT NULL,
    evidence_manifest_policy_version VARCHAR(64) NOT NULL,
    diagnosis_policy_version VARCHAR(64) NOT NULL,
    diagnostic_input_hash VARCHAR(64) NOT NULL,
    status VARCHAR(32) NOT NULL,
    result_type VARCHAR(64),
    actor_id UUID NOT NULL,
    correlation_id UUID NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    completed_at TIMESTAMP WITH TIME ZONE,
    CONSTRAINT uq_diagnosis_run_tenant
        UNIQUE (run_id, tenant_id),
    CONSTRAINT uq_diagnosis_run_evidence_policy
        UNIQUE (tenant_id, evidence_package_id, diagnosis_policy_version),
    CONSTRAINT chk_diagnosis_policy_versions
        CHECK (
            contract_snapshot_version > 0
            AND LENGTH(TRIM(quality_policy_version)) > 0
            AND LENGTH(TRIM(evidence_manifest_policy_version)) > 0
            AND LENGTH(TRIM(diagnosis_policy_version)) > 0
        ),
    CONSTRAINT chk_diagnosis_input_hash
        CHECK (diagnostic_input_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT chk_diagnosis_run_status
        CHECK (status IN ('PENDING', 'COMPLETED')),
    CONSTRAINT chk_diagnosis_result_type
        CHECK (
            result_type IS NULL
            OR result_type IN ('NO_BREACH', 'BREACH_DETECTED', 'INCONCLUSIVE')
        ),
    CONSTRAINT chk_diagnosis_run_completion
        CHECK (
            (
                status = 'PENDING'
                AND result_type IS NULL
                AND completed_at IS NULL
            )
            OR (
                status = 'COMPLETED'
                AND result_type IS NOT NULL
                AND completed_at IS NOT NULL
            )
        )
);

CREATE INDEX idx_diagnosis_runs_tenant_shipment
    ON diagnosis_diagnostic_runs (tenant_id, shipment_id, completed_at DESC);

CREATE INDEX idx_diagnosis_runs_input_hash
    ON diagnosis_diagnostic_runs (tenant_id, diagnostic_input_hash);

CREATE TABLE diagnosis_rule_evaluations (
    rule_evaluation_id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    run_id UUID NOT NULL,
    rule_id VARCHAR(128) NOT NULL,
    outcome VARCHAR(32) NOT NULL,
    decision_trace JSONB NOT NULL,
    explanation TEXT NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_diagnosis_rule_run
        FOREIGN KEY (run_id, tenant_id)
        REFERENCES diagnosis_diagnostic_runs (run_id, tenant_id),
    CONSTRAINT uq_diagnosis_rule_per_run
        UNIQUE (run_id, rule_id),
    CONSTRAINT chk_diagnosis_rule_id
        CHECK (LENGTH(TRIM(rule_id)) > 0),
    CONSTRAINT chk_diagnosis_rule_outcome
        CHECK (outcome IN ('PASSED', 'FAILED', 'NOT_APPLICABLE', 'INCONCLUSIVE')),
    CONSTRAINT chk_diagnosis_rule_decision_trace
        CHECK (
            jsonb_typeof(decision_trace) = 'array'
            AND jsonb_array_length(decision_trace) > 0
        ),
    CONSTRAINT chk_diagnosis_rule_explanation
        CHECK (LENGTH(TRIM(explanation)) > 0)
);

CREATE INDEX idx_diagnosis_rule_evaluations_run
    ON diagnosis_rule_evaluations (tenant_id, run_id, rule_id);

CREATE TABLE diagnosis_outbox_events (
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

CREATE INDEX idx_diagnosis_outbox_unprocessed
    ON diagnosis_outbox_events (recorded_at)
    WHERE processed_at IS NULL;

CREATE FUNCTION diagnosis_reject_immutable_mutation()
RETURNS TRIGGER AS $$
BEGIN
    RAISE EXCEPTION '% is immutable', TG_TABLE_NAME;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_diagnosis_rule_evaluations_immutable
    BEFORE UPDATE OR DELETE ON diagnosis_rule_evaluations
    FOR EACH ROW
    EXECUTE FUNCTION diagnosis_reject_immutable_mutation();

CREATE FUNCTION diagnosis_guard_run_mutation()
RETURNS TRIGGER AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION 'diagnosis_diagnostic_runs cannot be deleted';
    END IF;

    IF OLD.status = 'COMPLETED' THEN
        RAISE EXCEPTION 'completed diagnostic runs are immutable';
    END IF;

    IF NEW.run_id IS DISTINCT FROM OLD.run_id
        OR NEW.tenant_id IS DISTINCT FROM OLD.tenant_id
        OR NEW.shipment_id IS DISTINCT FROM OLD.shipment_id
        OR NEW.evidence_package_id IS DISTINCT FROM OLD.evidence_package_id
        OR NEW.contract_snapshot_id IS DISTINCT FROM OLD.contract_snapshot_id
        OR NEW.contract_snapshot_version IS DISTINCT FROM OLD.contract_snapshot_version
        OR NEW.quality_policy_version IS DISTINCT FROM OLD.quality_policy_version
        OR NEW.evidence_manifest_policy_version IS DISTINCT FROM OLD.evidence_manifest_policy_version
        OR NEW.diagnosis_policy_version IS DISTINCT FROM OLD.diagnosis_policy_version
        OR NEW.diagnostic_input_hash IS DISTINCT FROM OLD.diagnostic_input_hash
        OR NEW.actor_id IS DISTINCT FROM OLD.actor_id
        OR NEW.correlation_id IS DISTINCT FROM OLD.correlation_id
        OR NEW.created_at IS DISTINCT FROM OLD.created_at
    THEN
        RAISE EXCEPTION 'diagnostic run identity, policy versions, and input hash are immutable';
    END IF;

    IF NOT (OLD.status = 'PENDING' AND NEW.status = 'COMPLETED') THEN
        RAISE EXCEPTION 'invalid diagnostic run transition: % -> %', OLD.status, NEW.status;
    END IF;

    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_diagnosis_runs_guard
    BEFORE UPDATE OR DELETE ON diagnosis_diagnostic_runs
    FOR EACH ROW
    EXECUTE FUNCTION diagnosis_guard_run_mutation();

REVOKE UPDATE, DELETE ON diagnosis_rule_evaluations FROM PUBLIC;
REVOKE DELETE ON diagnosis_diagnostic_runs FROM PUBLIC;

