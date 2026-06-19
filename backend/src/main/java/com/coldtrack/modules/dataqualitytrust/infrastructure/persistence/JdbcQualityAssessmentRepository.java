package com.coldtrack.modules.dataqualitytrust.infrastructure.persistence;

import com.coldtrack.modules.dataqualitytrust.domain.AffectedReference;
import com.coldtrack.modules.dataqualitytrust.domain.AnomalyType;
import com.coldtrack.modules.dataqualitytrust.domain.ConfidenceScore;
import com.coldtrack.modules.dataqualitytrust.domain.DataQualityAnomaly;
import com.coldtrack.modules.dataqualitytrust.domain.GapWindow;
import com.coldtrack.modules.dataqualitytrust.domain.QualityAssessment;
import com.coldtrack.modules.dataqualitytrust.domain.QualityAssessmentRepository;
import com.coldtrack.modules.dataqualitytrust.domain.QualityAssessmentStatus;
import com.coldtrack.modules.dataqualitytrust.domain.QualityPolicyVersion;
import com.coldtrack.modules.dataqualitytrust.domain.ScoreBreakdown;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcQualityAssessmentRepository implements QualityAssessmentRepository {

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public JdbcQualityAssessmentRepository(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    @Override
    public void save(QualityAssessment assessment) {
        if (assessment == null) {
            throw new IllegalArgumentException("Quality assessment is required");
        }
        if (assessment.status() != QualityAssessmentStatus.COMPLETED) {
            throw new IllegalArgumentException("Only completed quality assessments can be persisted");
        }

        jdbcTemplate.update(
                "INSERT INTO dataqualitytrust_quality_assessments "
                        + "(assessment_id, tenant_id, shipment_id, import_batch_id, policy_version, status, "
                        + "base_score, gap_penalty, unordered_penalty, confidence_score, anomaly_counts, "
                        + "created_at, evaluated_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?)",
                assessment.id(),
                assessment.tenantId(),
                assessment.shipmentId(),
                assessment.batchId(),
                assessment.policyVersion().name(),
                assessment.status().name(),
                assessment.scoreBreakdown().baseScore(),
                assessment.scoreBreakdown().gapPenalty(),
                assessment.scoreBreakdown().unorderedPenalty(),
                assessment.confidenceScore().value(),
                anomalyCountsJson(assessment.anomalies()),
                Timestamp.from(assessment.evaluatedAt()),
                Timestamp.from(assessment.evaluatedAt()));

        for (DataQualityAnomaly anomaly : assessment.anomalies()) {
            appendAnomaly(assessment, anomaly);
        }
    }

    @Override
    public Optional<QualityAssessment> findByBatchAndPolicyVersion(
            UUID tenantId,
            UUID batchId,
            QualityPolicyVersion policyVersion) {
        return jdbcTemplate.query(
                        "SELECT assessment_id, tenant_id, shipment_id, import_batch_id, policy_version, status, "
                                + "base_score, gap_penalty, unordered_penalty, confidence_score, evaluated_at "
                                + "FROM dataqualitytrust_quality_assessments "
                                + "WHERE tenant_id = ? AND import_batch_id = ? AND policy_version = ?",
                        (resultSet, rowNum) -> mapAssessment(resultSet),
                        tenantId,
                        batchId,
                        policyVersion.name())
                .stream()
                .findFirst();
    }

    @Override
    public Optional<QualityAssessment> findById(UUID tenantId, UUID assessmentId) {
        return jdbcTemplate.query(
                        "SELECT assessment_id, tenant_id, shipment_id, import_batch_id, policy_version, status, "
                                + "base_score, gap_penalty, unordered_penalty, confidence_score, evaluated_at "
                                + "FROM dataqualitytrust_quality_assessments "
                                + "WHERE tenant_id = ? AND assessment_id = ?",
                        (resultSet, rowNum) -> mapAssessment(resultSet),
                        tenantId,
                        assessmentId)
                .stream()
                .findFirst();
    }

    @Override
    public Optional<QualityAssessment> findLatestByShipment(UUID tenantId, UUID shipmentId) {
        return jdbcTemplate.query(
                        "SELECT assessment_id, tenant_id, shipment_id, import_batch_id, policy_version, status, "
                                + "base_score, gap_penalty, unordered_penalty, confidence_score, evaluated_at "
                                + "FROM dataqualitytrust_quality_assessments "
                                + "WHERE tenant_id = ? AND shipment_id = ? AND status = 'COMPLETED' "
                                + "ORDER BY evaluated_at DESC, assessment_id DESC LIMIT 1",
                        (resultSet, rowNum) -> mapAssessment(resultSet),
                        tenantId,
                        shipmentId)
                .stream()
                .findFirst();
    }

    private void appendAnomaly(QualityAssessment assessment, DataQualityAnomaly anomaly) {
        jdbcTemplate.update(
                "INSERT INTO dataqualitytrust_anomalies "
                        + "(anomaly_id, tenant_id, assessment_id, anomaly_type, affected_reference, "
                        + "explanation, gap_start_at, gap_end_at, created_at) "
                        + "VALUES (?, ?, ?, ?, ?::jsonb, ?, ?, ?, ?)",
                anomaly.id(),
                anomaly.tenantId(),
                assessment.id(),
                anomaly.type().name(),
                affectedReferenceJson(anomaly.affectedReference()),
                anomaly.explanation(),
                timestampOrNull(anomaly.affectedReference().gapWindow() == null
                        ? null
                        : anomaly.affectedReference().gapWindow().start()),
                timestampOrNull(anomaly.affectedReference().gapWindow() == null
                        ? null
                        : anomaly.affectedReference().gapWindow().end()),
                Timestamp.from(assessment.evaluatedAt()));
    }

    private QualityAssessment mapAssessment(ResultSet resultSet) throws SQLException {
        UUID assessmentId = resultSet.getObject("assessment_id", UUID.class);
        UUID tenantId = resultSet.getObject("tenant_id", UUID.class);
        UUID shipmentId = resultSet.getObject("shipment_id", UUID.class);
        UUID batchId = resultSet.getObject("import_batch_id", UUID.class);
        QualityPolicyVersion policyVersion = QualityPolicyVersion.valueOf(resultSet.getString("policy_version"));
        QualityAssessmentStatus status = QualityAssessmentStatus.valueOf(resultSet.getString("status"));
        Instant evaluatedAt = instantOrNull(resultSet, "evaluated_at");

        return QualityAssessment.rehydrate(
                assessmentId,
                tenantId,
                shipmentId,
                batchId,
                policyVersion,
                status,
                confidenceScoreOrNull(resultSet),
                scoreBreakdownOrNull(resultSet),
                evaluatedAt,
                readAnomalies(tenantId, assessmentId, shipmentId, batchId, policyVersion));
    }

    private List<DataQualityAnomaly> readAnomalies(
            UUID tenantId,
            UUID assessmentId,
            UUID shipmentId,
            UUID batchId,
            QualityPolicyVersion policyVersion) {
        return jdbcTemplate.query(
                "SELECT anomaly_id, anomaly_type, affected_reference::text AS affected_reference, explanation, "
                        + "gap_start_at, gap_end_at "
                        + "FROM dataqualitytrust_anomalies "
                        + "WHERE tenant_id = ? AND assessment_id = ? "
                        + "ORDER BY created_at ASC, anomaly_id ASC",
                (resultSet, rowNum) -> mapAnomaly(resultSet, tenantId, shipmentId, batchId, policyVersion),
                tenantId,
                assessmentId);
    }

    private DataQualityAnomaly mapAnomaly(
            ResultSet resultSet,
            UUID tenantId,
            UUID shipmentId,
            UUID batchId,
            QualityPolicyVersion policyVersion) throws SQLException {
        return new DataQualityAnomaly(
                resultSet.getObject("anomaly_id", UUID.class),
                tenantId,
                shipmentId,
                batchId,
                policyVersion,
                AnomalyType.valueOf(resultSet.getString("anomaly_type")),
                affectedReference(resultSet),
                resultSet.getString("explanation"));
    }

    private AffectedReference affectedReference(ResultSet resultSet) throws SQLException {
        Map<String, Object> payload = readJson(resultSet.getString("affected_reference"));
        AffectedReference.Kind kind = AffectedReference.Kind.valueOf((String) payload.get("kind"));
        return switch (kind) {
            case ROW -> AffectedReference.row(uuid(payload.get("rowId")));
            case OBSERVATION -> AffectedReference.observation(uuid(payload.get("observationId")));
            case ROW_AND_OBSERVATION -> AffectedReference.rowAndObservation(
                    uuid(payload.get("rowId")),
                    uuid(payload.get("observationId")));
            case GAP_WINDOW -> AffectedReference.gap(GapWindow.of(
                    resultSet.getTimestamp("gap_start_at").toInstant(),
                    resultSet.getTimestamp("gap_end_at").toInstant()));
        };
    }

    private String affectedReferenceJson(AffectedReference reference) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("kind", reference.kind().name());
        payload.put("rowId", reference.rowId());
        payload.put("observationId", reference.observationId());
        return toJson(payload);
    }

    private String anomalyCountsJson(List<DataQualityAnomaly> anomalies) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (AnomalyType type : AnomalyType.values()) {
            int count = (int) anomalies.stream()
                    .filter(anomaly -> anomaly.type() == type)
                    .count();
            if (count > 0) {
                counts.put(type.name(), count);
            }
        }
        return toJson(counts);
    }

    private ConfidenceScore confidenceScoreOrNull(ResultSet resultSet) throws SQLException {
        return resultSet.getBigDecimal("confidence_score") == null
                ? null
                : ConfidenceScore.of(resultSet.getBigDecimal("confidence_score"));
    }

    private ScoreBreakdown scoreBreakdownOrNull(ResultSet resultSet) throws SQLException {
        if (resultSet.getBigDecimal("base_score") == null) {
            return null;
        }
        return ScoreBreakdown.of(
                resultSet.getBigDecimal("base_score"),
                resultSet.getBigDecimal("gap_penalty"),
                resultSet.getBigDecimal("unordered_penalty"),
                resultSet.getBigDecimal("confidence_score"));
    }

    private UUID uuid(Object value) {
        if (value == null) {
            return null;
        }
        return value instanceof UUID uuid ? uuid : UUID.fromString(value.toString());
    }

    private Map<String, Object> readJson(String json) {
        try {
            return objectMapper.readValue(json, MAP_TYPE);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not deserialize data quality JSON", exception);
        }
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not serialize data quality JSON", exception);
        }
    }

    private Timestamp timestampOrNull(Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }

    private Instant instantOrNull(ResultSet resultSet, String columnName) throws SQLException {
        Timestamp timestamp = resultSet.getTimestamp(columnName);
        return timestamp == null ? null : timestamp.toInstant();
    }
}
