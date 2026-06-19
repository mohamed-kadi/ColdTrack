CREATE TABLE diagnosis_verdicts (
    verdict_id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    shipment_id UUID NOT NULL,
    diagnostic_run_id UUID NOT NULL,
    evidence_package_id UUID NOT NULL,
    diagnosis_policy_version VARCHAR(64) NOT NULL,
    verdict_type VARCHAR(64) NOT NULL,
    actor_id UUID NOT NULL,
    correlation_id UUID NOT NULL,
    causation_id UUID,
    issued_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_diagnosis_verdict_tenant
        UNIQUE (verdict_id, tenant_id),
    CONSTRAINT uq_diagnosis_verdict_run
        UNIQUE (diagnostic_run_id),
    CONSTRAINT fk_diagnosis_verdict_run
        FOREIGN KEY (diagnostic_run_id, tenant_id)
        REFERENCES diagnosis_diagnostic_runs (run_id, tenant_id),
    CONSTRAINT chk_diagnosis_verdict_policy_version
        CHECK (LENGTH(TRIM(diagnosis_policy_version)) > 0),
    CONSTRAINT chk_diagnosis_verdict_type
        CHECK (verdict_type IN ('NO_BREACH', 'BREACH_ATTRIBUTED', 'INCONCLUSIVE'))
);

CREATE INDEX idx_diagnosis_verdicts_latest_shipment
    ON diagnosis_verdicts (tenant_id, shipment_id, issued_at DESC);

CREATE TABLE diagnosis_responsibility_attributions (
    attribution_id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    verdict_id UUID NOT NULL,
    responsible_party_type VARCHAR(64) NOT NULL,
    responsible_party_reference UUID,
    responsibility_percentage NUMERIC(6, 3) NOT NULL,
    attribution_confidence NUMERIC(8, 6) NOT NULL,
    explanation TEXT NOT NULL,
    evidence_references JSONB NOT NULL,
    rule_references JSONB NOT NULL,
    decision_trace JSONB NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT fk_diagnosis_attribution_verdict
        FOREIGN KEY (verdict_id, tenant_id)
        REFERENCES diagnosis_verdicts (verdict_id, tenant_id),
    CONSTRAINT chk_diagnosis_attribution_party_type
        CHECK (
            responsible_party_type IN (
                'SUPPLIER',
                'CARRIER',
                'WAREHOUSE',
                'RETAILER_INTERNAL',
                'EQUIPMENT',
                'UNKNOWN'
            )
        ),
    CONSTRAINT chk_diagnosis_responsibility_percentage
        CHECK (responsibility_percentage >= 0.0 AND responsibility_percentage <= 100.0),
    CONSTRAINT chk_diagnosis_attribution_confidence
        CHECK (attribution_confidence >= 0.0 AND attribution_confidence <= 1.0),
    CONSTRAINT chk_diagnosis_attribution_explanation
        CHECK (LENGTH(TRIM(explanation)) > 0),
    CONSTRAINT chk_diagnosis_attribution_decision_trace
        CHECK (
            jsonb_typeof(decision_trace) = 'array'
            AND jsonb_array_length(decision_trace) > 0
        ),
    CONSTRAINT chk_diagnosis_known_party_references
        CHECK (
            responsible_party_type = 'UNKNOWN'
            OR (
                jsonb_typeof(evidence_references) = 'array'
                AND jsonb_array_length(evidence_references) > 0
                AND jsonb_typeof(rule_references) = 'array'
                AND jsonb_array_length(rule_references) > 0
            )
        ),
    CONSTRAINT chk_diagnosis_unknown_party_reference
        CHECK (
            responsible_party_type <> 'UNKNOWN'
            OR responsible_party_reference IS NULL
        )
);

CREATE INDEX idx_diagnosis_attributions_verdict
    ON diagnosis_responsibility_attributions (tenant_id, verdict_id);

CREATE TABLE diagnosis_processed_events (
    tenant_id UUID NOT NULL,
    consumer_name VARCHAR(255) NOT NULL,
    event_id UUID NOT NULL,
    processed_at TIMESTAMP WITH TIME ZONE NOT NULL,
    PRIMARY KEY (consumer_name, event_id),
    CONSTRAINT chk_diagnosis_processed_event_consumer_name
        CHECK (LENGTH(TRIM(consumer_name)) > 0)
);

CREATE INDEX idx_diagnosis_processed_events_tenant
    ON diagnosis_processed_events (tenant_id, processed_at);

CREATE TRIGGER trg_diagnosis_verdicts_immutable
    BEFORE UPDATE OR DELETE ON diagnosis_verdicts
    FOR EACH ROW
    EXECUTE FUNCTION diagnosis_reject_immutable_mutation();

CREATE TRIGGER trg_diagnosis_attributions_immutable
    BEFORE UPDATE OR DELETE ON diagnosis_responsibility_attributions
    FOR EACH ROW
    EXECUTE FUNCTION diagnosis_reject_immutable_mutation();

CREATE TRIGGER trg_diagnosis_processed_events_immutable
    BEFORE UPDATE OR DELETE ON diagnosis_processed_events
    FOR EACH ROW
    EXECUTE FUNCTION diagnosis_reject_immutable_mutation();

CREATE FUNCTION diagnosis_check_attribution_percentage_total()
RETURNS TRIGGER AS $$
DECLARE
    target_verdict_id UUID;
    target_tenant_id UUID;
    total_percentage NUMERIC(12, 3);
BEGIN
    target_verdict_id := COALESCE(NEW.verdict_id, OLD.verdict_id);
    target_tenant_id := COALESCE(NEW.tenant_id, OLD.tenant_id);

    SELECT COALESCE(SUM(responsibility_percentage), 0)
    INTO total_percentage
    FROM diagnosis_responsibility_attributions
    WHERE tenant_id = target_tenant_id
      AND verdict_id = target_verdict_id;

    IF total_percentage <> 100.000 THEN
        RAISE EXCEPTION
            'responsibility attribution percentages for verdict % must total 100.000, got %',
            target_verdict_id,
            total_percentage;
    END IF;

    RETURN NULL;
END;
$$ LANGUAGE plpgsql;

CREATE CONSTRAINT TRIGGER trg_diagnosis_attribution_percentage_total
    AFTER INSERT OR UPDATE OR DELETE ON diagnosis_responsibility_attributions
    DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW
    EXECUTE FUNCTION diagnosis_check_attribution_percentage_total();

REVOKE UPDATE, DELETE ON diagnosis_verdicts FROM PUBLIC;
REVOKE UPDATE, DELETE ON diagnosis_responsibility_attributions FROM PUBLIC;
REVOKE UPDATE, DELETE ON diagnosis_processed_events FROM PUBLIC;

