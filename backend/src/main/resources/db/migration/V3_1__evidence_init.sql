CREATE TABLE evidence_packages (
    package_id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    shipment_id UUID NOT NULL,
    version INTEGER NOT NULL,
    status VARCHAR(32) NOT NULL,
    contract_snapshot_id UUID NOT NULL,
    contract_snapshot_version INTEGER NOT NULL,
    quality_policy_version VARCHAR(64) NOT NULL,
    evidence_manifest_policy_version VARCHAR(64) NOT NULL,
    diagnosis_policy_version VARCHAR(64) NOT NULL,
    manifest_checksum VARCHAR(64) NOT NULL,
    manifest_item_count INTEGER NOT NULL,
    actor_id UUID NOT NULL,
    correlation_id UUID NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    sealed_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_evidence_package_tenant
        UNIQUE (package_id, tenant_id),
    CONSTRAINT uq_evidence_package_version
        UNIQUE (tenant_id, shipment_id, version),
    CONSTRAINT chk_evidence_package_version
        CHECK (version > 0),
    CONSTRAINT chk_evidence_package_status
        CHECK (status = 'SEALED'),
    CONSTRAINT chk_evidence_policy_versions
        CHECK (
            contract_snapshot_version > 0
            AND LENGTH(TRIM(quality_policy_version)) > 0
            AND LENGTH(TRIM(evidence_manifest_policy_version)) > 0
            AND LENGTH(TRIM(diagnosis_policy_version)) > 0
        ),
    CONSTRAINT chk_evidence_manifest_checksum
        CHECK (manifest_checksum ~ '^[0-9a-f]{64}$'),
    CONSTRAINT chk_evidence_manifest_item_count
        CHECK (manifest_item_count > 0)
);

CREATE INDEX idx_evidence_packages_tenant_shipment_version
    ON evidence_packages (tenant_id, shipment_id, version DESC);

CREATE INDEX idx_evidence_packages_checksum
    ON evidence_packages (tenant_id, manifest_checksum);

CREATE TABLE evidence_manifest_items (
    manifest_item_id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    package_id UUID NOT NULL,
    canonical_order INTEGER NOT NULL,
    canonical_key TEXT NOT NULL,
    source_module VARCHAR(64) NOT NULL,
    reference_type VARCHAR(64) NOT NULL,
    reference_id TEXT NOT NULL,
    reference_version TEXT,
    content_hash VARCHAR(64) NOT NULL,
    captured_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_evidence_manifest_item_tenant_package
        UNIQUE (manifest_item_id, tenant_id, package_id),
    CONSTRAINT uq_evidence_manifest_item_order
        UNIQUE (package_id, canonical_order),
    CONSTRAINT uq_evidence_manifest_item_canonical_key
        UNIQUE (package_id, canonical_key),
    CONSTRAINT fk_evidence_manifest_item_package
        FOREIGN KEY (package_id, tenant_id)
        REFERENCES evidence_packages (package_id, tenant_id),
    CONSTRAINT chk_evidence_manifest_item_order
        CHECK (canonical_order > 0),
    CONSTRAINT chk_evidence_manifest_item_canonical_key
        CHECK (LENGTH(TRIM(canonical_key)) > 0),
    CONSTRAINT chk_evidence_manifest_item_source_module
        CHECK (
            source_module IN (
                'shipmentcustody',
                'networktrust',
                'observationsinspections',
                'dataqualitytrust',
                'contractscompliance',
                'evidence',
                'diagnosis'
            )
        ),
    CONSTRAINT chk_evidence_manifest_item_reference_type
        CHECK (
            reference_type IN (
                'SHIPMENT_LIFECYCLE',
                'CUSTODY_WINDOW',
                'CONTRACT_SNAPSHOT',
                'OBSERVATION_SET',
                'OBSERVATION_IMPORT_BATCH',
                'QUALITY_ASSESSMENT',
                'INSPECTION_SET',
                'DIAGNOSTIC_RUN'
            )
        ),
    CONSTRAINT chk_evidence_manifest_item_reference_id
        CHECK (LENGTH(TRIM(reference_id)) > 0),
    CONSTRAINT chk_evidence_manifest_item_content_hash
        CHECK (content_hash ~ '^[0-9a-f]{64}$')
);

CREATE INDEX idx_evidence_manifest_items_package_order
    ON evidence_manifest_items (tenant_id, package_id, canonical_order);

CREATE INDEX idx_evidence_manifest_items_reference
    ON evidence_manifest_items (tenant_id, source_module, reference_type, reference_id);

CREATE TABLE evidence_outbox_events (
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

CREATE INDEX idx_evidence_outbox_unprocessed
    ON evidence_outbox_events (recorded_at)
    WHERE processed_at IS NULL;

CREATE FUNCTION evidence_reject_immutable_mutation()
RETURNS TRIGGER AS $$
BEGIN
    RAISE EXCEPTION '% is immutable', TG_TABLE_NAME;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_evidence_packages_immutable
    BEFORE UPDATE OR DELETE ON evidence_packages
    FOR EACH ROW
    EXECUTE FUNCTION evidence_reject_immutable_mutation();

CREATE TRIGGER trg_evidence_manifest_items_immutable
    BEFORE UPDATE OR DELETE ON evidence_manifest_items
    FOR EACH ROW
    EXECUTE FUNCTION evidence_reject_immutable_mutation();

REVOKE UPDATE, DELETE ON evidence_packages FROM PUBLIC;
REVOKE UPDATE, DELETE ON evidence_manifest_items FROM PUBLIC;

