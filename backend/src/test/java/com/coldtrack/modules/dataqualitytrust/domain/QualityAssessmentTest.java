package com.coldtrack.modules.dataqualitytrust.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.coldtrack.modules.dataqualitytrust.domain.events.DataQualityAnomalyDetected;
import com.coldtrack.modules.dataqualitytrust.domain.events.QualityAssessmentCompleted;
import com.coldtrack.shared.events.DomainEvent;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class QualityAssessmentTest {

    private static final UUID TENANT_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID SHIPMENT_ID = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID BATCH_ID = UUID.fromString("00000000-0000-0000-0000-000000000003");
    private static final UUID ACTOR_ID = UUID.fromString("00000000-0000-0000-0000-000000000004");
    private static final UUID CORRELATION_ID = UUID.fromString("00000000-0000-0000-0000-000000000005");
    private static final UUID CAUSATION_ID = UUID.fromString("00000000-0000-0000-0000-000000000006");
    private static final Instant EVALUATED_AT = Instant.parse("2026-05-30T08:01:00Z");

    @Test
    void completionStoresScoreAnomaliesAndEmitsMetadataRichEvents() {
        QualityAssessment assessment = QualityAssessment.pending(
                TENANT_ID,
                SHIPMENT_ID,
                BATCH_ID,
                QualityPolicyVersion.QUALITY_POLICY_V1);
        DataQualityAnomaly anomaly = DataQualityAnomaly.deterministic(
                TENANT_ID,
                SHIPMENT_ID,
                BATCH_ID,
                QualityPolicyVersion.QUALITY_POLICY_V1,
                AnomalyType.MISSING_TIMESTAMP,
                AffectedReference.row(UUID.randomUUID()),
                "Import row is missing occurred_at");
        QualityEvaluationResult result = QualityEvaluationResult.of(
                QualityPolicyVersion.QUALITY_POLICY_V1,
                ConfidenceScore.of(new BigDecimal("0.7500")),
                ScoreBreakdown.of(
                        new BigDecimal("0.8000"),
                        new BigDecimal("0.0500"),
                        new BigDecimal("0.0000"),
                        new BigDecimal("0.7500")),
                List.of(anomaly));

        assessment.complete(result, ACTOR_ID, CORRELATION_ID, CAUSATION_ID, EVALUATED_AT);

        assertThat(assessment.status()).isEqualTo(QualityAssessmentStatus.COMPLETED);
        assertThat(assessment.confidenceScore().value()).isEqualByComparingTo("0.7500");
        assertThat(assessment.anomalies()).containsExactly(anomaly);
        List<DomainEvent> events = assessment.pullDomainEvents();
        assertThat(events).hasSize(2);
        assertThat(events.get(0)).isInstanceOf(DataQualityAnomalyDetected.class);
        assertThat(events.get(1)).isInstanceOf(QualityAssessmentCompleted.class);
        assertEventEnvelope(events.get(0), assessment.id());
        assertEventEnvelope(events.get(1), assessment.id());
        QualityAssessmentCompleted completed = (QualityAssessmentCompleted) events.get(1);
        assertThat(completed.anomalyCount()).isEqualTo(1);
        assertThat(completed.anomalyCountsByType()).containsEntry("MISSING_TIMESTAMP", 1);
        assertThat(assessment.pullDomainEvents()).isEmpty();
    }

    @Test
    void completedAssessmentsAreImmutableAndConfidenceScoreIsBounded() {
        QualityAssessment assessment = QualityAssessment.pending(
                TENANT_ID,
                SHIPMENT_ID,
                BATCH_ID,
                QualityPolicyVersion.QUALITY_POLICY_V1);
        QualityEvaluationResult result = QualityEvaluationResult.of(
                QualityPolicyVersion.QUALITY_POLICY_V1,
                ConfidenceScore.zero(),
                ScoreBreakdown.of(
                        BigDecimal.ZERO,
                        BigDecimal.ZERO,
                        BigDecimal.ZERO,
                        BigDecimal.ZERO),
                List.of());
        assessment.complete(result, ACTOR_ID, CORRELATION_ID, CAUSATION_ID, EVALUATED_AT);

        assertThatThrownBy(() -> assessment.complete(result, ACTOR_ID, CORRELATION_ID, CAUSATION_ID, EVALUATED_AT))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("immutable");
        assertThatThrownBy(() -> ConfidenceScore.of(new BigDecimal("1.0001")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("between");
        assertThatThrownBy(() -> ConfidenceScore.of(new BigDecimal("-0.0001")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("between");
    }

    @Test
    void rejectsAnomaliesFromDifferentAssessmentInput() {
        DataQualityAnomaly wrongShipment = DataQualityAnomaly.deterministic(
                TENANT_ID,
                UUID.randomUUID(),
                BATCH_ID,
                QualityPolicyVersion.QUALITY_POLICY_V1,
                AnomalyType.MISSING_TIMESTAMP,
                AffectedReference.row(UUID.randomUUID()),
                "Import row is missing occurred_at");
        QualityEvaluationResult result = QualityEvaluationResult.of(
                QualityPolicyVersion.QUALITY_POLICY_V1,
                ConfidenceScore.zero(),
                ScoreBreakdown.of(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO),
                List.of(wrongShipment));
        QualityAssessment assessment = QualityAssessment.pending(
                TENANT_ID,
                SHIPMENT_ID,
                BATCH_ID,
                QualityPolicyVersion.QUALITY_POLICY_V1);

        assertThatThrownBy(() -> assessment.complete(result, ACTOR_ID, CORRELATION_ID, CAUSATION_ID, EVALUATED_AT))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("same assessment input");
    }

    private void assertEventEnvelope(DomainEvent event, UUID aggregateId) {
        assertThat(event.eventId()).isNotNull();
        assertThat(event.eventType()).isNotBlank();
        assertThat(event.eventVersion()).isEqualTo(1);
        assertThat(event.tenantId()).isEqualTo(TENANT_ID);
        assertThat(event.actorId()).isEqualTo(ACTOR_ID);
        assertThat(event.aggregateId()).isEqualTo(aggregateId);
        assertThat(event.correlationId()).isEqualTo(CORRELATION_ID);
        assertThat(event.causationId()).isEqualTo(CAUSATION_ID);
        assertThat(event.occurredAt()).isEqualTo(EVALUATED_AT);
        assertThat(event.recordedAt()).isNotNull();
    }
}
