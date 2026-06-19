package com.coldtrack.modules.diagnosis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.coldtrack.testsupport.PostgresIntegrationSupport;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;

class DiagnosisAttributionV2MigrationIntegrationTest extends PostgresIntegrationSupport {

    private static final UUID TENANT_ID = UUID.fromString("00000000-0000-0000-0000-000000004001");
    private static final UUID SHIPMENT_ID = UUID.fromString("00000000-0000-0000-0000-000000004002");
    private static final UUID RUN_ID = UUID.fromString("00000000-0000-0000-0000-000000004003");
    private static final UUID EVIDENCE_PACKAGE_ID = UUID.fromString("00000000-0000-0000-0000-000000004004");
    private static final UUID CONTRACT_SNAPSHOT_ID = UUID.fromString("00000000-0000-0000-0000-000000004005");
    private static final UUID ACTOR_ID = UUID.fromString("00000000-0000-0000-0000-000000004006");
    private static final UUID CORRELATION_ID = UUID.fromString("00000000-0000-0000-0000-000000004007");
    private static final UUID VERDICT_ID = UUID.fromString("00000000-0000-0000-0000-000000004008");
    private static final UUID ATTRIBUTION_ID = UUID.fromString("00000000-0000-0000-0000-000000004009");
    private static final UUID RESPONSIBLE_PARTY_ID = UUID.fromString("00000000-0000-0000-0000-000000004010");
    private static final Instant NOW = Instant.parse("2026-06-18T12:00:00Z");

    @Test
    void sprintThreeUnknownAttributionRemainsBackwardCompatibleWithV2Defaults() {
        insertRunAndVerdict();
        insertUnknownAttributionWithSprintThreeColumns("100.000");

        assertThat(jdbcTemplate.queryForObject("""
                SELECT custody_references::text
                FROM diagnosis_responsibility_attributions
                WHERE attribution_id = ?
                """, String.class, ATTRIBUTION_ID)).isEqualTo("[]");
        assertThat(jdbcTemplate.queryForObject("""
                SELECT contract_rule_references::text
                FROM diagnosis_responsibility_attributions
                WHERE attribution_id = ?
                """, String.class, ATTRIBUTION_ID)).isEqualTo("[]");
        assertThat(jdbcTemplate.queryForObject("""
                SELECT confidence_breakdown::text
                FROM diagnosis_responsibility_attributions
                WHERE attribution_id = ?
                """, String.class, ATTRIBUTION_ID)).isEqualTo("{}");
    }

    @Test
    void knownPartyAttributionRequiresCustodyReferencesContractRuleReferencesAndConfidenceBreakdown() {
        insertRunAndVerdict();

        assertThatThrownBy(() -> insertKnownPartyAttribution(
                "[]",
                "[\"CONTRACT_TERM:temperature-responsibility\"]",
                "{\"quality\":1.0}"))
                .isInstanceOf(DataAccessException.class);

        assertThatThrownBy(() -> insertKnownPartyAttribution(
                "[\"CUSTODY_WINDOW:carrier-a\"]",
                "[]",
                "{\"quality\":1.0}"))
                .isInstanceOf(DataAccessException.class);

        assertThatThrownBy(() -> insertKnownPartyAttribution(
                "[\"CUSTODY_WINDOW:carrier-a\"]",
                "[\"CONTRACT_TERM:temperature-responsibility\"]",
                "{}"))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void knownPartyAttributionCanPersistV2ReferencesForEventReconstruction() {
        insertRunAndVerdict();
        insertKnownPartyAttribution(
                "[\"CUSTODY_WINDOW:carrier-a\"]",
                "[\"CONTRACT_TERM:temperature-responsibility\"]",
                "{\"quality\":1.0,\"custodyMatch\":1.0,\"contractRule\":1.0}");

        assertThat(jdbcTemplate.queryForObject("""
                SELECT custody_references::text
                FROM diagnosis_responsibility_attributions
                WHERE attribution_id = ?
                """, String.class, ATTRIBUTION_ID)).contains("CUSTODY_WINDOW:carrier-a");
        assertThat(jdbcTemplate.queryForObject("""
                SELECT contract_rule_references::text
                FROM diagnosis_responsibility_attributions
                WHERE attribution_id = ?
                """, String.class, ATTRIBUTION_ID)).contains("CONTRACT_TERM:temperature-responsibility");
        assertThat(jdbcTemplate.queryForObject("""
                SELECT confidence_breakdown::text
                FROM diagnosis_responsibility_attributions
                WHERE attribution_id = ?
                """, String.class, ATTRIBUTION_ID)).contains("custodyMatch");
    }

    @Test
    void existingImmutabilityVerdictUniquenessAndPercentageTotalRulesRemainEnforced() {
        insertRunAndVerdict();
        insertUnknownAttributionWithSprintThreeColumns("100.000");

        assertThatThrownBy(() -> jdbcTemplate.update("""
                UPDATE diagnosis_responsibility_attributions
                SET confidence_breakdown = '{"changed": true}'::jsonb
                WHERE attribution_id = ?
                """, ATTRIBUTION_ID))
                .isInstanceOf(DataAccessException.class);

        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO diagnosis_verdicts (
                    verdict_id, tenant_id, shipment_id, diagnostic_run_id, evidence_package_id,
                    diagnosis_policy_version, verdict_type, actor_id, correlation_id, causation_id, issued_at
                )
                VALUES (?, ?, ?, ?, ?, 'DIAGNOSIS_POLICY_V1', 'NO_BREACH', ?, ?, NULL, ?)
                """,
                UUID.fromString("00000000-0000-0000-0000-000000004011"),
                TENANT_ID,
                SHIPMENT_ID,
                RUN_ID,
                EVIDENCE_PACKAGE_ID,
                ACTOR_ID,
                CORRELATION_ID,
                Timestamp.from(NOW)))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void percentageTotalRuleStillRequiresAttributionsToTotalOneHundredPercent() {
        insertRunAndVerdict();

        assertThatThrownBy(() -> insertUnknownAttributionWithSprintThreeColumns("90.000"))
                .isInstanceOf(DataAccessException.class);
    }

    private void insertRunAndVerdict() {
        jdbcTemplate.update("""
                INSERT INTO diagnosis_diagnostic_runs (
                    run_id, tenant_id, shipment_id, evidence_package_id, contract_snapshot_id,
                    contract_snapshot_version, quality_policy_version, evidence_manifest_policy_version,
                    diagnosis_policy_version, diagnostic_input_hash, status, result_type, actor_id,
                    correlation_id, created_at, completed_at
                )
                VALUES (?, ?, ?, ?, ?, 1, 'QUALITY_POLICY_V1', 'EVIDENCE_MANIFEST_POLICY_V1',
                    'DIAGNOSIS_POLICY_V1', 'aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa',
                    'COMPLETED', 'BREACH_DETECTED', ?, ?, ?, ?)
                """,
                RUN_ID,
                TENANT_ID,
                SHIPMENT_ID,
                EVIDENCE_PACKAGE_ID,
                CONTRACT_SNAPSHOT_ID,
                ACTOR_ID,
                CORRELATION_ID,
                Timestamp.from(NOW),
                Timestamp.from(NOW));

        jdbcTemplate.update("""
                INSERT INTO diagnosis_verdicts (
                    verdict_id, tenant_id, shipment_id, diagnostic_run_id, evidence_package_id,
                    diagnosis_policy_version, verdict_type, actor_id, correlation_id, causation_id, issued_at
                )
                VALUES (?, ?, ?, ?, ?, 'DIAGNOSIS_POLICY_V1', 'BREACH_ATTRIBUTED', ?, ?, NULL, ?)
                """,
                VERDICT_ID,
                TENANT_ID,
                SHIPMENT_ID,
                RUN_ID,
                EVIDENCE_PACKAGE_ID,
                ACTOR_ID,
                CORRELATION_ID,
                Timestamp.from(NOW));
    }

    private void insertUnknownAttributionWithSprintThreeColumns(String percentage) {
        jdbcTemplate.update("""
                INSERT INTO diagnosis_responsibility_attributions (
                    attribution_id, tenant_id, verdict_id, responsible_party_type, responsible_party_reference,
                    responsibility_percentage, attribution_confidence, explanation, evidence_references,
                    rule_references, decision_trace, created_at
                )
                VALUES (?, ?, ?, 'UNKNOWN', NULL, ?::numeric, 1.000000, 'Unknown attribution',
                    '[]'::jsonb, '[]'::jsonb, '["UNKNOWN"]'::jsonb, ?)
                """,
                ATTRIBUTION_ID,
                TENANT_ID,
                VERDICT_ID,
                percentage,
                Timestamp.from(NOW));
    }

    private void insertKnownPartyAttribution(
            String custodyReferences,
            String contractRuleReferences,
            String confidenceBreakdown) {
        jdbcTemplate.update("""
                INSERT INTO diagnosis_responsibility_attributions (
                    attribution_id, tenant_id, verdict_id, responsible_party_type, responsible_party_reference,
                    responsibility_percentage, attribution_confidence, explanation, evidence_references,
                    rule_references, decision_trace, custody_references, contract_rule_references,
                    confidence_breakdown, created_at
                )
                VALUES (?, ?, ?, 'CARRIER', ?, 100.000, 1.000000, 'Carrier attribution',
                    '["OBSERVATION:temperature-1"]'::jsonb, '["RULE:CUSTODY_WINDOW_MATCHING"]'::jsonb,
                    '["TRACE:carrier"]'::jsonb, ?::jsonb, ?::jsonb, ?::jsonb, ?)
                """,
                ATTRIBUTION_ID,
                TENANT_ID,
                VERDICT_ID,
                RESPONSIBLE_PARTY_ID,
                custodyReferences,
                contractRuleReferences,
                confidenceBreakdown,
                Timestamp.from(NOW));
    }
}
