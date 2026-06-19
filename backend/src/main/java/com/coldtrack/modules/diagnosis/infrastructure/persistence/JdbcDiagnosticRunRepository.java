package com.coldtrack.modules.diagnosis.infrastructure.persistence;

import com.coldtrack.modules.diagnosis.domain.DiagnosisPolicyVersion;
import com.coldtrack.modules.diagnosis.domain.DiagnosticEvidenceReference;
import com.coldtrack.modules.diagnosis.domain.DiagnosticInputHash;
import com.coldtrack.modules.diagnosis.domain.DiagnosticOutcome;
import com.coldtrack.modules.diagnosis.domain.DiagnosticRuleEvaluation;
import com.coldtrack.modules.diagnosis.domain.DiagnosticRuleId;
import com.coldtrack.modules.diagnosis.domain.DiagnosticRuleResult;
import com.coldtrack.modules.diagnosis.domain.DiagnosticRun;
import com.coldtrack.modules.diagnosis.domain.DiagnosticRunId;
import com.coldtrack.modules.diagnosis.domain.DiagnosticRunRepository;
import com.coldtrack.shared.contracts.PolicyVersionSet;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcDiagnosticRunRepository implements DiagnosticRunRepository {

    private static final TypeReference<List<DiagnosticEvidenceReference>> TRACE_TYPE = new TypeReference<>() {
    };

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public JdbcDiagnosticRunRepository(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    @Override
    public void append(DiagnosticRun diagnosticRun) {
        if (diagnosticRun == null) {
            throw new IllegalArgumentException("Diagnostic run is required");
        }

        jdbcTemplate.update(
                "INSERT INTO diagnosis_diagnostic_runs "
                        + "(run_id, tenant_id, shipment_id, evidence_package_id, contract_snapshot_id, "
                        + "contract_snapshot_version, quality_policy_version, evidence_manifest_policy_version, "
                        + "diagnosis_policy_version, diagnostic_input_hash, status, result_type, actor_id, "
                        + "correlation_id, created_at, completed_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'COMPLETED', ?, ?, ?, ?, ?)",
                diagnosticRun.id().value(),
                diagnosticRun.tenantId(),
                diagnosticRun.shipmentId(),
                diagnosticRun.evidencePackageId(),
                diagnosticRun.contractSnapshotId(),
                diagnosticRun.policyVersionSet().contractSnapshotVersion(),
                diagnosticRun.policyVersionSet().qualityPolicyVersion(),
                diagnosticRun.policyVersionSet().evidenceManifestPolicyVersion(),
                diagnosticRun.policyVersion().name(),
                diagnosticRun.inputHash().value(),
                diagnosticRun.outcome().name(),
                diagnosticRun.actorId(),
                diagnosticRun.correlationId(),
                Timestamp.from(diagnosticRun.completedAt()),
                Timestamp.from(diagnosticRun.completedAt()));

        for (DiagnosticRuleEvaluation evaluation : diagnosticRun.ruleEvaluations()) {
            appendRuleEvaluation(diagnosticRun, evaluation);
        }
    }

    @Override
    public Optional<DiagnosticRun> readById(UUID tenantId, DiagnosticRunId runId) {
        return jdbcTemplate.query(
                        selectRunSql() + " WHERE tenant_id = ? AND run_id = ?",
                        (resultSet, rowNum) -> mapRun(resultSet),
                        tenantId,
                        runId.value())
                .stream()
                .findFirst();
    }

    @Override
    public Optional<DiagnosticRun> readByEvidencePackageAndPolicyVersion(
            UUID tenantId,
            UUID evidencePackageId,
            DiagnosisPolicyVersion policyVersion) {
        return jdbcTemplate.query(
                        selectRunSql()
                                + " WHERE tenant_id = ? AND evidence_package_id = ? AND diagnosis_policy_version = ?",
                        (resultSet, rowNum) -> mapRun(resultSet),
                        tenantId,
                        evidencePackageId,
                        policyVersion.name())
                .stream()
                .findFirst();
    }

    @Override
    public List<DiagnosticRun> readByShipment(UUID tenantId, UUID shipmentId, int offset, int limit) {
        return jdbcTemplate.query(
                selectRunSql()
                        + " WHERE tenant_id = ? AND shipment_id = ? "
                        + "ORDER BY completed_at DESC, run_id DESC OFFSET ? LIMIT ?",
                (resultSet, rowNum) -> mapRun(resultSet),
                tenantId,
                shipmentId,
                offset,
                limit);
    }

    private void appendRuleEvaluation(DiagnosticRun diagnosticRun, DiagnosticRuleEvaluation evaluation) {
        jdbcTemplate.update(
                "INSERT INTO diagnosis_rule_evaluations "
                        + "(rule_evaluation_id, tenant_id, run_id, rule_id, outcome, decision_trace, "
                        + "explanation, created_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?::jsonb, ?, ?)",
                evaluation.id(),
                diagnosticRun.tenantId(),
                diagnosticRun.id().value(),
                evaluation.ruleId().value(),
                evaluation.result().name(),
                toJson(evaluation.evidenceReferences()),
                evaluation.explanation(),
                Timestamp.from(diagnosticRun.completedAt()));
    }

    private DiagnosticRun mapRun(ResultSet resultSet) throws SQLException {
        UUID tenantId = resultSet.getObject("tenant_id", UUID.class);
        DiagnosticRunId runId = DiagnosticRunId.of(resultSet.getObject("run_id", UUID.class));
        DiagnosisPolicyVersion policyVersion = DiagnosisPolicyVersion.from(
                resultSet.getString("diagnosis_policy_version"));
        return DiagnosticRun.rehydrate(
                runId,
                tenantId,
                resultSet.getObject("shipment_id", UUID.class),
                resultSet.getObject("evidence_package_id", UUID.class),
                resultSet.getObject("contract_snapshot_id", UUID.class),
                new PolicyVersionSet(
                        resultSet.getInt("contract_snapshot_version"),
                        resultSet.getString("quality_policy_version"),
                        resultSet.getString("evidence_manifest_policy_version"),
                        policyVersion.name()),
                policyVersion,
                DiagnosticInputHash.of(resultSet.getString("diagnostic_input_hash")),
                DiagnosticOutcome.valueOf(resultSet.getString("result_type")),
                resultSet.getObject("actor_id", UUID.class),
                resultSet.getObject("correlation_id", UUID.class),
                resultSet.getTimestamp("completed_at").toInstant(),
                readRuleEvaluations(tenantId, runId));
    }

    private List<DiagnosticRuleEvaluation> readRuleEvaluations(UUID tenantId, DiagnosticRunId runId) {
        return jdbcTemplate.query(
                "SELECT rule_evaluation_id, rule_id, outcome, decision_trace::text AS decision_trace, explanation "
                        + "FROM diagnosis_rule_evaluations "
                        + "WHERE tenant_id = ? AND run_id = ? "
                        + "ORDER BY rule_id ASC",
                (resultSet, rowNum) -> mapRuleEvaluation(resultSet),
                tenantId,
                runId.value());
    }

    private DiagnosticRuleEvaluation mapRuleEvaluation(ResultSet resultSet) throws SQLException {
        DiagnosticRuleResult result = DiagnosticRuleResult.valueOf(resultSet.getString("outcome"));
        return DiagnosticRuleEvaluation.rehydrate(
                resultSet.getObject("rule_evaluation_id", UUID.class),
                DiagnosticRuleId.of(resultSet.getString("rule_id")),
                result,
                diagnosticOutcome(result),
                resultSet.getString("explanation"),
                fromJson(resultSet.getString("decision_trace")));
    }

    private String selectRunSql() {
        return "SELECT run_id, tenant_id, shipment_id, evidence_package_id, contract_snapshot_id, "
                + "contract_snapshot_version, quality_policy_version, evidence_manifest_policy_version, "
                + "diagnosis_policy_version, diagnostic_input_hash, result_type, actor_id, correlation_id, completed_at "
                + "FROM diagnosis_diagnostic_runs";
    }

    private DiagnosticOutcome diagnosticOutcome(DiagnosticRuleResult result) {
        if (result == DiagnosticRuleResult.FAILED) {
            return DiagnosticOutcome.BREACH_DETECTED;
        }
        if (result == DiagnosticRuleResult.INCONCLUSIVE) {
            return DiagnosticOutcome.INCONCLUSIVE;
        }
        return DiagnosticOutcome.NO_BREACH;
    }

    private String toJson(List<DiagnosticEvidenceReference> references) {
        try {
            return objectMapper.writeValueAsString(references);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not serialize diagnostic decision trace", exception);
        }
    }

    private List<DiagnosticEvidenceReference> fromJson(String json) {
        try {
            return objectMapper.readValue(json, TRACE_TYPE);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not deserialize diagnostic decision trace", exception);
        }
    }
}
