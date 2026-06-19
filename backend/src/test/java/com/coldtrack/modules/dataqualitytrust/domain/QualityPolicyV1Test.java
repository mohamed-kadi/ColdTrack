package com.coldtrack.modules.dataqualitytrust.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class QualityPolicyV1Test {

    private static final UUID TENANT_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID SHIPMENT_ID = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID BATCH_ID = UUID.fromString("00000000-0000-0000-0000-000000000003");
    private static final Instant RECEIVED_AT = Instant.parse("2026-05-30T08:00:00Z");
    private static final String CHECKSUM = "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb";

    private final QualityPolicyV1 policy = new QualityPolicyV1();

    @Test
    void producesDeterministicAnomaliesAndScoreForSameInput() {
        QualityEvaluationInput input = mixedQualityInput();

        QualityEvaluationResult first = policy.evaluate(input);
        QualityEvaluationResult second = policy.evaluate(input);

        assertThat(first.policyVersion()).isEqualTo(QualityPolicyVersion.QUALITY_POLICY_V1);
        assertThat(first.confidenceScore().value()).isEqualByComparingTo("0.5000");
        assertThat(first.scoreBreakdown().baseScore()).isEqualByComparingTo("0.6000");
        assertThat(first.scoreBreakdown().gapPenalty()).isEqualByComparingTo("0.0500");
        assertThat(first.scoreBreakdown().unorderedPenalty()).isEqualByComparingTo("0.0500");
        assertThat(first.scoreBreakdown().finalScore()).isEqualByComparingTo("0.5000");
        assertThat(first.anomalies())
                .extracting(DataQualityAnomaly::type)
                .containsExactly(
                        AnomalyType.MISSING_TIMESTAMP,
                        AnomalyType.DUPLICATE_OBSERVATION,
                        AnomalyType.UNORDERED_SEQUENCE,
                        AnomalyType.MISSING_DATA_GAP);
        assertThat(second.anomalies())
                .extracting(DataQualityAnomaly::id)
                .containsExactlyElementsOf(first.anomalies().stream()
                        .map(DataQualityAnomaly::id)
                        .toList());
    }

    @Test
    void floorsConfidenceScoreAtZeroWhenPenaltiesExceedBaseScore() {
        UUID row1 = UUID.randomUUID();
        UUID row2 = UUID.randomUUID();
        UUID row3 = UUID.randomUUID();
        UUID obs1 = UUID.randomUUID();
        UUID obs2 = UUID.randomUUID();
        UUID obs3 = UUID.randomUUID();
        QualityEvaluationInput input = input(
                List.of(
                        normalized(row1, 1, "2026-05-30T08:00:00Z", obs1),
                        normalized(row2, 2, "2026-05-30T08:20:00Z", obs2),
                        normalized(row3, 3, "2026-05-30T08:40:00Z", obs3),
                        rejected(UUID.randomUUID(), 4, ImportReason.MISSING_TEMPERATURE.name()),
                        rejected(UUID.randomUUID(), 5, ImportReason.MALFORMED_TIMESTAMP.name()),
                        rejected(UUID.randomUUID(), 6, ImportReason.MISSING_TIMESTAMP.name()),
                        rejected(UUID.randomUUID(), 7, ImportReason.MALFORMED_TEMPERATURE.name()),
                        rejected(UUID.randomUUID(), 8, ImportReason.FUTURE_TIMESTAMP.name()),
                        duplicate(UUID.randomUUID(), 9),
                        duplicate(UUID.randomUUID(), 10)),
                List.of(
                        observation(obs1, row1, "2026-05-30T08:00:00Z"),
                        observation(obs2, row2, "2026-05-30T08:20:00Z"),
                        observation(obs3, row3, "2026-05-30T08:40:00Z")),
                10,
                3,
                5,
                2);

        QualityEvaluationResult result = policy.evaluate(input);

        assertThat(result.scoreBreakdown().baseScore()).isEqualByComparingTo("0.3000");
        assertThat(result.scoreBreakdown().gapPenalty()).isEqualByComparingTo("0.1000");
        assertThat(result.confidenceScore().value()).isEqualByComparingTo("0.2000");
    }

    @Test
    void rejectsInputForAnotherPolicyVersionOrIncompleteBatch() {
        assertThatThrownBy(() -> new QualityEvaluationInput(
                        TENANT_ID,
                        SHIPMENT_ID,
                        BATCH_ID,
                        QualityPolicyVersion.QUALITY_POLICY_V1,
                        CHECKSUM,
                        "PROCESSING",
                        0,
                        0,
                        0,
                        0,
                        RECEIVED_AT,
                        RECEIVED_AT,
                        List.of(),
                        List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("completed import batch");
    }

    private QualityEvaluationInput mixedQualityInput() {
        UUID row1 = UUID.randomUUID();
        UUID row2 = UUID.randomUUID();
        UUID row3 = UUID.randomUUID();
        UUID row4 = UUID.randomUUID();
        UUID row5 = UUID.randomUUID();
        UUID obs1 = UUID.randomUUID();
        UUID obs2 = UUID.randomUUID();
        UUID obs5 = UUID.randomUUID();
        return input(
                List.of(
                        normalized(row1, 1, "2026-05-30T08:00:00Z", obs1),
                        normalized(row2, 2, "2026-05-30T07:50:00Z", obs2),
                        rejected(row3, 3, ImportReason.MISSING_TIMESTAMP.name()),
                        duplicate(row4, 4),
                        normalized(row5, 5, "2026-05-30T08:40:00Z", obs5)),
                List.of(
                        observation(obs1, row1, "2026-05-30T08:00:00Z"),
                        observation(obs2, row2, "2026-05-30T07:50:00Z"),
                        observation(obs5, row5, "2026-05-30T08:40:00Z")),
                5,
                3,
                1,
                1);
    }

    private QualityEvaluationInput input(
            List<QualityEvaluationInput.ImportRowInput> rows,
            List<QualityEvaluationInput.ObservationInput> observations,
            int total,
            int normalized,
            int rejected,
            int duplicate) {
        return new QualityEvaluationInput(
                TENANT_ID,
                SHIPMENT_ID,
                BATCH_ID,
                QualityPolicyVersion.QUALITY_POLICY_V1,
                CHECKSUM,
                "COMPLETED",
                total,
                normalized,
                rejected,
                duplicate,
                RECEIVED_AT,
                RECEIVED_AT.plusSeconds(60),
                rows,
                observations);
    }

    private QualityEvaluationInput.ImportRowInput normalized(
            UUID rowId,
            int rowNumber,
            String occurredAt,
            UUID observationId) {
        return new QualityEvaluationInput.ImportRowInput(
                rowId,
                rowNumber,
                occurredAt + ",2.4,logger-" + rowNumber,
                occurredAt,
                "2.4",
                "logger-" + rowNumber,
                "NORMALIZED",
                null,
                observationId);
    }

    private QualityEvaluationInput.ImportRowInput rejected(UUID rowId, int rowNumber, String reason) {
        return new QualityEvaluationInput.ImportRowInput(
                rowId,
                rowNumber,
                ",,logger-" + rowNumber,
                "",
                "",
                "logger-" + rowNumber,
                "REJECTED",
                reason,
                null);
    }

    private QualityEvaluationInput.ImportRowInput duplicate(UUID rowId, int rowNumber) {
        return new QualityEvaluationInput.ImportRowInput(
                rowId,
                rowNumber,
                "2026-05-30T08:00:00Z,2.4,logger-duplicate",
                "2026-05-30T08:00:00Z",
                "2.4",
                "logger-duplicate",
                "DUPLICATE",
                null,
                null);
    }

    private QualityEvaluationInput.ObservationInput observation(UUID observationId, UUID rowId, String occurredAt) {
        return new QualityEvaluationInput.ObservationInput(
                observationId,
                rowId,
                "TEMPERATURE",
                new BigDecimal("2.4"),
                "CSV_IMPORT",
                "logger",
                Instant.parse(occurredAt),
                RECEIVED_AT);
    }

    private enum ImportReason {
        MISSING_TIMESTAMP,
        MALFORMED_TIMESTAMP,
        FUTURE_TIMESTAMP,
        MISSING_TEMPERATURE,
        MALFORMED_TEMPERATURE
    }
}
