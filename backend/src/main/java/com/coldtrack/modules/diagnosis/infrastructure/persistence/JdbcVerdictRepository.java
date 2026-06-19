package com.coldtrack.modules.diagnosis.infrastructure.persistence;

import com.coldtrack.modules.diagnosis.domain.AttributionConfidence;
import com.coldtrack.modules.diagnosis.domain.AttributionExplanation;
import com.coldtrack.modules.diagnosis.domain.DecisionTrace;
import com.coldtrack.modules.diagnosis.domain.DiagnosisPolicyVersion;
import com.coldtrack.modules.diagnosis.domain.DiagnosticEvidenceReference;
import com.coldtrack.modules.diagnosis.domain.DiagnosticRuleId;
import com.coldtrack.modules.diagnosis.domain.DiagnosticRunId;
import com.coldtrack.modules.diagnosis.domain.ResponsibilityAttribution;
import com.coldtrack.modules.diagnosis.domain.ResponsibilityAttributionId;
import com.coldtrack.modules.diagnosis.domain.ResponsibilityPercentage;
import com.coldtrack.modules.diagnosis.domain.ResponsiblePartyReference;
import com.coldtrack.modules.diagnosis.domain.ResponsiblePartyType;
import com.coldtrack.modules.diagnosis.domain.Verdict;
import com.coldtrack.modules.diagnosis.domain.VerdictId;
import com.coldtrack.modules.diagnosis.domain.VerdictRepository;
import com.coldtrack.modules.diagnosis.domain.VerdictType;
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
public class JdbcVerdictRepository implements VerdictRepository {

    private static final TypeReference<List<DiagnosticEvidenceReference>> EVIDENCE_REFERENCES_TYPE =
            new TypeReference<>() {
            };
    private static final TypeReference<List<String>> STRING_LIST_TYPE = new TypeReference<>() {
    };

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public JdbcVerdictRepository(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean append(Verdict verdict) {
        if (verdict == null) {
            throw new IllegalArgumentException("Verdict is required");
        }

        int rows = jdbcTemplate.update(
                "INSERT INTO diagnosis_verdicts "
                        + "(verdict_id, tenant_id, shipment_id, diagnostic_run_id, evidence_package_id, "
                        + "diagnosis_policy_version, verdict_type, actor_id, correlation_id, causation_id, issued_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) "
                        + "ON CONFLICT DO NOTHING",
                verdict.id().value(),
                verdict.tenantId(),
                verdict.shipmentId(),
                verdict.diagnosticRunId().value(),
                verdict.evidencePackageId(),
                verdict.diagnosisPolicyVersion().name(),
                verdict.verdictType().name(),
                verdict.actorId(),
                verdict.correlationId(),
                verdict.causationId(),
                Timestamp.from(verdict.issuedAt()));
        if (rows == 0) {
            return false;
        }
        for (ResponsibilityAttribution attribution : verdict.attributions()) {
            appendAttribution(verdict, attribution);
        }
        return true;
    }

    @Override
    public Optional<Verdict> readById(UUID tenantId, VerdictId verdictId) {
        return jdbcTemplate.query(
                        selectVerdictSql() + " WHERE tenant_id = ? AND verdict_id = ?",
                        (resultSet, rowNum) -> mapVerdict(resultSet),
                        tenantId,
                        verdictId.value())
                .stream()
                .findFirst();
    }

    @Override
    public Optional<Verdict> readByDiagnosticRun(UUID tenantId, DiagnosticRunId diagnosticRunId) {
        return jdbcTemplate.query(
                        selectVerdictSql() + " WHERE tenant_id = ? AND diagnostic_run_id = ?",
                        (resultSet, rowNum) -> mapVerdict(resultSet),
                        tenantId,
                        diagnosticRunId.value())
                .stream()
                .findFirst();
    }

    @Override
    public Optional<Verdict> readLatestByShipment(UUID tenantId, UUID shipmentId) {
        return jdbcTemplate.query(
                        selectVerdictSql()
                                + " WHERE tenant_id = ? AND shipment_id = ? "
                                + "ORDER BY issued_at DESC, verdict_id DESC LIMIT 1",
                        (resultSet, rowNum) -> mapVerdict(resultSet),
                        tenantId,
                        shipmentId)
                .stream()
                .findFirst();
    }

    @Override
    public List<Verdict> readByShipment(UUID tenantId, UUID shipmentId, int offset, int limit) {
        return jdbcTemplate.query(
                selectVerdictSql()
                        + " WHERE tenant_id = ? AND shipment_id = ? "
                        + "ORDER BY issued_at DESC, verdict_id DESC OFFSET ? LIMIT ?",
                (resultSet, rowNum) -> mapVerdict(resultSet),
                tenantId,
                shipmentId,
                offset,
                limit);
    }

    private void appendAttribution(Verdict verdict, ResponsibilityAttribution attribution) {
        jdbcTemplate.update(
                "INSERT INTO diagnosis_responsibility_attributions "
                        + "(attribution_id, tenant_id, verdict_id, responsible_party_type, responsible_party_reference, "
                        + "responsibility_percentage, attribution_confidence, explanation, evidence_references, "
                        + "rule_references, decision_trace, created_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?::jsonb, ?::jsonb, ?)",
                attribution.id().value(),
                verdict.tenantId(),
                verdict.id().value(),
                attribution.responsiblePartyType().name(),
                attribution.responsiblePartyReference() == null ? null : attribution.responsiblePartyReference().value(),
                attribution.percentage().value(),
                attribution.confidence().value(),
                attribution.explanation().value(),
                toJson(attribution.decisionTrace().evidenceReferences()),
                toJson(attribution.decisionTrace().ruleReferences().stream()
                        .map(DiagnosticRuleId::value)
                        .toList()),
                toJson(decisionTraceEntries(attribution.decisionTrace())),
                Timestamp.from(verdict.issuedAt()));
    }

    private Verdict mapVerdict(ResultSet resultSet) throws SQLException {
        UUID tenantId = resultSet.getObject("tenant_id", UUID.class);
        VerdictId verdictId = VerdictId.of(resultSet.getObject("verdict_id", UUID.class));
        return Verdict.rehydrate(
                verdictId,
                tenantId,
                resultSet.getObject("shipment_id", UUID.class),
                DiagnosticRunId.of(resultSet.getObject("diagnostic_run_id", UUID.class)),
                resultSet.getObject("evidence_package_id", UUID.class),
                DiagnosisPolicyVersion.from(resultSet.getString("diagnosis_policy_version")),
                VerdictType.valueOf(resultSet.getString("verdict_type")),
                resultSet.getObject("actor_id", UUID.class),
                resultSet.getObject("correlation_id", UUID.class),
                resultSet.getObject("causation_id", UUID.class),
                resultSet.getTimestamp("issued_at").toInstant(),
                readAttributions(tenantId, verdictId));
    }

    private List<ResponsibilityAttribution> readAttributions(UUID tenantId, VerdictId verdictId) {
        return jdbcTemplate.query(
                "SELECT attribution_id, responsible_party_type, responsible_party_reference, "
                        + "responsibility_percentage, attribution_confidence, explanation, "
                        + "evidence_references::text AS evidence_references, rule_references::text AS rule_references "
                        + "FROM diagnosis_responsibility_attributions "
                        + "WHERE tenant_id = ? AND verdict_id = ? "
                        + "ORDER BY attribution_id ASC",
                (resultSet, rowNum) -> mapAttribution(verdictId, resultSet),
                tenantId,
                verdictId.value());
    }

    private ResponsibilityAttribution mapAttribution(
            VerdictId verdictId,
            ResultSet resultSet) throws SQLException {
        return ResponsibilityAttribution.rehydrate(
                ResponsibilityAttributionId.of(resultSet.getObject("attribution_id", UUID.class)),
                verdictId,
                ResponsiblePartyType.valueOf(resultSet.getString("responsible_party_type")),
                resultSet.getObject("responsible_party_reference", UUID.class) == null
                        ? null
                        : ResponsiblePartyReference.of(resultSet.getObject("responsible_party_reference", UUID.class)),
                ResponsibilityPercentage.of(resultSet.getBigDecimal("responsibility_percentage")),
                AttributionConfidence.of(resultSet.getBigDecimal("attribution_confidence")),
                AttributionExplanation.of(resultSet.getString("explanation")),
                DecisionTrace.of(
                        fromJson(resultSet.getString("evidence_references"), EVIDENCE_REFERENCES_TYPE),
                        fromJson(resultSet.getString("rule_references"), STRING_LIST_TYPE).stream()
                                .map(DiagnosticRuleId::of)
                                .toList()));
    }

    private String selectVerdictSql() {
        return "SELECT verdict_id, tenant_id, shipment_id, diagnostic_run_id, evidence_package_id, "
                + "diagnosis_policy_version, verdict_type, actor_id, correlation_id, causation_id, issued_at "
                + "FROM diagnosis_verdicts";
    }

    private List<String> decisionTraceEntries(DecisionTrace decisionTrace) {
        return List.of(decisionTrace.canonicalKey());
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not serialize verdict data", exception);
        }
    }

    private <T> T fromJson(String json, TypeReference<T> typeReference) {
        try {
            return objectMapper.readValue(json, typeReference);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not deserialize verdict data", exception);
        }
    }
}
