package com.coldtrack.modules.dataqualitytrust;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.coldtrack.modules.dataqualitytrust.domain.AffectedReference;
import com.coldtrack.modules.dataqualitytrust.domain.AnomalyType;
import com.coldtrack.modules.dataqualitytrust.domain.ConfidenceScore;
import com.coldtrack.modules.dataqualitytrust.domain.DataQualityAnomaly;
import com.coldtrack.modules.dataqualitytrust.domain.DataQualityTrustOutbox;
import com.coldtrack.modules.dataqualitytrust.domain.QualityAssessment;
import com.coldtrack.modules.dataqualitytrust.domain.QualityAssessmentRepository;
import com.coldtrack.modules.dataqualitytrust.domain.QualityEvaluationResult;
import com.coldtrack.modules.dataqualitytrust.domain.QualityPolicyVersion;
import com.coldtrack.modules.dataqualitytrust.domain.ScoreBreakdown;
import com.coldtrack.shared.events.DomainEvent;
import com.coldtrack.testsupport.PostgresIntegrationSupport;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;

class DataQualityTrustPersistenceIntegrationTest extends PostgresIntegrationSupport {

    private static final UUID TENANT_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID SHIPMENT_ID = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID ACTOR_ID = UUID.fromString("00000000-0000-0000-0000-000000000003");
    private static final UUID CORRELATION_ID = UUID.fromString("00000000-0000-0000-0000-000000000004");
    private static final UUID CAUSATION_ID = UUID.fromString("00000000-0000-0000-0000-000000000005");

    @Autowired
    private QualityAssessmentRepository repository;

    @Autowired
    private DataQualityTrustOutbox outbox;

    @Test
    void persistsCompletedAssessmentAnomaliesLatestQueryAndOutboxEvents() {
        QualityAssessment older = completedAssessment(
                UUID.fromString("00000000-0000-0000-0000-000000000010"),
                Instant.parse("2026-05-30T08:01:00Z"));
        QualityAssessment latest = completedAssessment(
                UUID.fromString("00000000-0000-0000-0000-000000000011"),
                Instant.parse("2026-05-30T08:02:00Z"));
        List<DomainEvent> latestEvents = latest.pullDomainEvents();

        repository.save(older);
        repository.save(latest);
        outbox.append(latestEvents);

        assertThat(repository.findByBatchAndPolicyVersion(
                        TENANT_ID,
                        latest.batchId(),
                        QualityPolicyVersion.QUALITY_POLICY_V1))
                .hasValueSatisfying(assessment -> {
                    assertThat(assessment.confidenceScore().value()).isEqualByComparingTo("0.7500");
                    assertThat(assessment.anomalies()).hasSize(1);
                });
        assertThat(repository.findLatestByShipment(TENANT_ID, SHIPMENT_ID))
                .hasValueSatisfying(assessment -> assertThat(assessment.batchId()).isEqualTo(latest.batchId()));
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM dataqualitytrust_anomalies",
                Integer.class))
                .isEqualTo(2);
        assertThat(jdbcTemplate.queryForList(
                        "SELECT event_type FROM dataqualitytrust_outbox_events ORDER BY event_type",
                        String.class))
                .containsExactly("DataQualityAnomalyDetected", "QualityAssessmentCompleted");
    }

    @Test
    void databaseRejectsUpdateAndDeleteOfCompletedAssessmentsAndAnomalies() {
        QualityAssessment assessment = completedAssessment(
                UUID.fromString("00000000-0000-0000-0000-000000000012"),
                Instant.parse("2026-05-30T08:03:00Z"));
        repository.save(assessment);
        UUID anomalyId = assessment.anomalies().get(0).id();

        assertThatThrownBy(() -> jdbcTemplate.update(
                        "UPDATE dataqualitytrust_quality_assessments SET confidence_score = 0.1 WHERE assessment_id = ?",
                        assessment.id()))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("completed quality assessments are immutable");
        assertThatThrownBy(() -> jdbcTemplate.update(
                        "DELETE FROM dataqualitytrust_quality_assessments WHERE assessment_id = ?",
                        assessment.id()))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("cannot be deleted");
        assertThatThrownBy(() -> jdbcTemplate.update(
                        "UPDATE dataqualitytrust_anomalies SET explanation = 'changed' WHERE anomaly_id = ?",
                        anomalyId))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("immutable");
        assertThatThrownBy(() -> jdbcTemplate.update(
                        "DELETE FROM dataqualitytrust_anomalies WHERE anomaly_id = ?",
                        anomalyId))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("immutable");
    }

    private QualityAssessment completedAssessment(UUID batchId, Instant evaluatedAt) {
        QualityAssessment assessment = QualityAssessment.pending(
                TENANT_ID,
                SHIPMENT_ID,
                batchId,
                QualityPolicyVersion.QUALITY_POLICY_V1);
        DataQualityAnomaly anomaly = DataQualityAnomaly.deterministic(
                TENANT_ID,
                SHIPMENT_ID,
                batchId,
                QualityPolicyVersion.QUALITY_POLICY_V1,
                AnomalyType.MISSING_TIMESTAMP,
                AffectedReference.row(UUID.randomUUID()),
                "Import row is missing occurred_at");
        assessment.complete(
                QualityEvaluationResult.of(
                        QualityPolicyVersion.QUALITY_POLICY_V1,
                        ConfidenceScore.of(new BigDecimal("0.7500")),
                        ScoreBreakdown.of(
                                new BigDecimal("0.8000"),
                                new BigDecimal("0.0500"),
                                new BigDecimal("0.0000"),
                                new BigDecimal("0.7500")),
                        List.of(anomaly)),
                ACTOR_ID,
                CORRELATION_ID,
                CAUSATION_ID,
                evaluatedAt);
        return assessment;
    }
}
