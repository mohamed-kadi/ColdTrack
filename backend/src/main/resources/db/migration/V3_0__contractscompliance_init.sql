CREATE TABLE contractscompliance_contract_snapshots (
    snapshot_id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    shipment_id UUID NOT NULL,
    version INTEGER NOT NULL,
    status VARCHAR(32) NOT NULL,
    superseded_snapshot_id UUID,
    actor_id UUID NOT NULL,
    correlation_id UUID NOT NULL,
    captured_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_contractscompliance_snapshot_tenant
        UNIQUE (snapshot_id, tenant_id),
    CONSTRAINT uq_contractscompliance_snapshot_tenant_shipment
        UNIQUE (snapshot_id, tenant_id, shipment_id),
    CONSTRAINT uq_contractscompliance_snapshot_version
        UNIQUE (tenant_id, shipment_id, version),
    CONSTRAINT fk_contractscompliance_superseded_snapshot
        FOREIGN KEY (superseded_snapshot_id, tenant_id, shipment_id)
        REFERENCES contractscompliance_contract_snapshots (snapshot_id, tenant_id, shipment_id),
    CONSTRAINT chk_contractscompliance_snapshot_version
        CHECK (version > 0),
    CONSTRAINT chk_contractscompliance_snapshot_status
        CHECK (status = 'CAPTURED'),
    CONSTRAINT chk_contractscompliance_snapshot_supersession
        CHECK (
            (version = 1 AND superseded_snapshot_id IS NULL)
            OR (version > 1 AND superseded_snapshot_id IS NOT NULL)
        )
);

CREATE INDEX idx_contractscompliance_snapshots_tenant_shipment_version
    ON contractscompliance_contract_snapshots (tenant_id, shipment_id, version DESC);

CREATE TABLE contractscompliance_contract_snapshot_terms (
    term_id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    snapshot_id UUID NOT NULL,
    term_type VARCHAR(64) NOT NULL,
    source_label TEXT NOT NULL,
    description TEXT NOT NULL,
    minimum_temperature_c NUMERIC(10, 3),
    maximum_temperature_c NUMERIC(10, 3),
    max_excursion_duration_seconds INTEGER,
    responsible_party_type VARCHAR(64),
    responsible_party_reference UUID,
    contract_clause_reference TEXT,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_contractscompliance_term_tenant_snapshot
        UNIQUE (term_id, tenant_id, snapshot_id),
    CONSTRAINT fk_contractscompliance_term_snapshot
        FOREIGN KEY (snapshot_id, tenant_id)
        REFERENCES contractscompliance_contract_snapshots (snapshot_id, tenant_id),
    CONSTRAINT chk_contractscompliance_term_type
        CHECK (
            term_type IN (
                'TEMPERATURE_RANGE',
                'MAX_EXCURSION_DURATION',
                'RESPONSIBLE_PARTY_RULE',
                'HANDLING_REQUIREMENT'
            )
        ),
    CONSTRAINT chk_contractscompliance_term_source_label
        CHECK (LENGTH(TRIM(source_label)) > 0),
    CONSTRAINT chk_contractscompliance_term_description
        CHECK (LENGTH(TRIM(description)) > 0),
    CONSTRAINT chk_contractscompliance_temperature_range
        CHECK (
            (
                term_type = 'TEMPERATURE_RANGE'
                AND minimum_temperature_c IS NOT NULL
                AND maximum_temperature_c IS NOT NULL
                AND minimum_temperature_c <= maximum_temperature_c
                AND max_excursion_duration_seconds IS NULL
                AND responsible_party_type IS NULL
                AND responsible_party_reference IS NULL
            )
            OR term_type <> 'TEMPERATURE_RANGE'
        ),
    CONSTRAINT chk_contractscompliance_excursion_duration
        CHECK (
            (
                term_type = 'MAX_EXCURSION_DURATION'
                AND max_excursion_duration_seconds IS NOT NULL
                AND max_excursion_duration_seconds >= 0
                AND minimum_temperature_c IS NULL
                AND maximum_temperature_c IS NULL
                AND responsible_party_type IS NULL
                AND responsible_party_reference IS NULL
            )
            OR term_type <> 'MAX_EXCURSION_DURATION'
        ),
    CONSTRAINT chk_contractscompliance_responsible_party_rule
        CHECK (
            (
                term_type = 'RESPONSIBLE_PARTY_RULE'
                AND responsible_party_type IN (
                    'SUPPLIER',
                    'CARRIER',
                    'WAREHOUSE',
                    'RETAILER_INTERNAL',
                    'EQUIPMENT',
                    'UNKNOWN'
                )
                AND minimum_temperature_c IS NULL
                AND maximum_temperature_c IS NULL
                AND max_excursion_duration_seconds IS NULL
            )
            OR term_type <> 'RESPONSIBLE_PARTY_RULE'
        ),
    CONSTRAINT chk_contractscompliance_handling_requirement
        CHECK (
            (
                term_type = 'HANDLING_REQUIREMENT'
                AND minimum_temperature_c IS NULL
                AND maximum_temperature_c IS NULL
                AND max_excursion_duration_seconds IS NULL
                AND responsible_party_type IS NULL
                AND responsible_party_reference IS NULL
            )
            OR term_type <> 'HANDLING_REQUIREMENT'
        )
);

CREATE INDEX idx_contractscompliance_terms_tenant_snapshot
    ON contractscompliance_contract_snapshot_terms (tenant_id, snapshot_id, term_type);

CREATE TABLE contractscompliance_outbox_events (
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

CREATE INDEX idx_contractscompliance_outbox_unprocessed
    ON contractscompliance_outbox_events (recorded_at)
    WHERE processed_at IS NULL;

CREATE FUNCTION contractscompliance_guard_snapshot_insert()
RETURNS TRIGGER AS $$
DECLARE
    current_max_version INTEGER;
BEGIN
    SELECT COALESCE(MAX(version), 0)
    INTO current_max_version
    FROM contractscompliance_contract_snapshots
    WHERE tenant_id = NEW.tenant_id
      AND shipment_id = NEW.shipment_id;

    IF NEW.version <> current_max_version + 1 THEN
        RAISE EXCEPTION
            'contract snapshot versions must be monotonic and shipment-scoped: expected %, got %',
            current_max_version + 1,
            NEW.version;
    END IF;

    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_contractscompliance_snapshot_monotonic
    BEFORE INSERT ON contractscompliance_contract_snapshots
    FOR EACH ROW
    EXECUTE FUNCTION contractscompliance_guard_snapshot_insert();

CREATE FUNCTION contractscompliance_reject_immutable_mutation()
RETURNS TRIGGER AS $$
BEGIN
    RAISE EXCEPTION '% is immutable', TG_TABLE_NAME;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_contractscompliance_snapshots_immutable
    BEFORE UPDATE OR DELETE ON contractscompliance_contract_snapshots
    FOR EACH ROW
    EXECUTE FUNCTION contractscompliance_reject_immutable_mutation();

CREATE TRIGGER trg_contractscompliance_terms_immutable
    BEFORE UPDATE OR DELETE ON contractscompliance_contract_snapshot_terms
    FOR EACH ROW
    EXECUTE FUNCTION contractscompliance_reject_immutable_mutation();

REVOKE UPDATE, DELETE ON contractscompliance_contract_snapshots FROM PUBLIC;
REVOKE UPDATE, DELETE ON contractscompliance_contract_snapshot_terms FROM PUBLIC;

