ALTER TABLE diagnosis_responsibility_attributions
    ADD COLUMN custody_references JSONB NOT NULL DEFAULT '[]'::jsonb,
    ADD COLUMN contract_rule_references JSONB NOT NULL DEFAULT '[]'::jsonb,
    ADD COLUMN confidence_breakdown JSONB NOT NULL DEFAULT '{}'::jsonb;

ALTER TABLE diagnosis_responsibility_attributions
    ADD CONSTRAINT chk_diagnosis_attribution_v2_reference_shapes
        CHECK (
            jsonb_typeof(custody_references) = 'array'
            AND jsonb_typeof(contract_rule_references) = 'array'
            AND jsonb_typeof(confidence_breakdown) = 'object'
        )
        NOT VALID;

ALTER TABLE diagnosis_responsibility_attributions
    ADD CONSTRAINT chk_diagnosis_known_party_v2_references
        CHECK (
            responsible_party_type = 'UNKNOWN'
            OR (
                jsonb_array_length(custody_references) > 0
                AND jsonb_array_length(contract_rule_references) > 0
                AND confidence_breakdown <> '{}'::jsonb
            )
        )
        NOT VALID;

COMMENT ON COLUMN diagnosis_responsibility_attributions.custody_references IS
    'Immutable Sprint 4 custody-window references needed to reconstruct enriched ResponsibilityAttributed events.';
COMMENT ON COLUMN diagnosis_responsibility_attributions.contract_rule_references IS
    'Immutable Sprint 4 contract responsible-party rule references needed to reconstruct enriched ResponsibilityAttributed events.';
COMMENT ON COLUMN diagnosis_responsibility_attributions.confidence_breakdown IS
    'Immutable Sprint 4 deterministic confidence inputs and factors needed for audit and event reconstruction.';
