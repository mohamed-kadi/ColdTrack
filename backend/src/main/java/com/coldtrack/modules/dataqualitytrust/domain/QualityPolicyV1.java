package com.coldtrack.modules.dataqualitytrust.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class QualityPolicyV1 implements QualityPolicy {

    private static final Duration MISSING_GAP_THRESHOLD = Duration.ofMinutes(15);
    private static final BigDecimal GAP_PENALTY_PER_GAP = new BigDecimal("0.0500");
    private static final BigDecimal MAX_GAP_PENALTY = new BigDecimal("0.5000");
    private static final BigDecimal UNORDERED_SEQUENCE_PENALTY = new BigDecimal("0.0500");
    private static final BigDecimal ZERO = new BigDecimal("0.0000");

    @Override
    public QualityPolicyVersion version() {
        return QualityPolicyVersion.QUALITY_POLICY_V1;
    }

    @Override
    public QualityEvaluationResult evaluate(QualityEvaluationInput input) {
        requireInput(input);
        List<DataQualityAnomaly> anomalies = new ArrayList<>();
        Map<UUID, QualityEvaluationInput.ObservationInput> observationsById = observationsById(input);
        Map<UUID, QualityEvaluationInput.ObservationInput> observationsByRowId = observationsByRowId(input);
        List<QualityEvaluationInput.ImportRowInput> rows = input.rows().stream()
                .sorted(Comparator.comparingInt(QualityEvaluationInput.ImportRowInput::rowNumber))
                .toList();

        for (QualityEvaluationInput.ImportRowInput row : rows) {
            if (row.hasOutcome("REJECTED")) {
                AnomalyType type = anomalyTypeForRejection(row.rejectionReason());
                if (type != null) {
                    anomalies.add(anomaly(input, type, AffectedReference.row(row.importRowId()), explanationFor(type)));
                }
            }
            if (row.hasOutcome("DUPLICATE")) {
                anomalies.add(anomaly(
                        input,
                        AnomalyType.DUPLICATE_OBSERVATION,
                        AffectedReference.row(row.importRowId()),
                        "Duplicate observation source fact was preserved but not appended"));
            }
        }

        boolean unorderedSequenceExists = detectUnorderedSequence(input, rows, observationsById, anomalies);
        int gapCount = detectMissingGaps(input, observationsByRowId, anomalies);
        ScoreBreakdown scoreBreakdown = score(input, gapCount, unorderedSequenceExists);

        return QualityEvaluationResult.of(
                version(),
                ConfidenceScore.of(scoreBreakdown.finalScore()),
                scoreBreakdown,
                anomalies);
    }

    private void requireInput(QualityEvaluationInput input) {
        if (input == null) {
            throw new IllegalArgumentException("Quality evaluation input is required");
        }
        if (input.policyVersion() != version()) {
            throw new IllegalArgumentException("QualityPolicyV1 can evaluate QUALITY_POLICY_V1 input only");
        }
    }

    private boolean detectUnorderedSequence(
            QualityEvaluationInput input,
            List<QualityEvaluationInput.ImportRowInput> rows,
            Map<UUID, QualityEvaluationInput.ObservationInput> observationsById,
            List<DataQualityAnomaly> anomalies) {
        QualityEvaluationInput.ObservationInput maxSeen = null;
        boolean unorderedSequenceExists = false;

        for (QualityEvaluationInput.ImportRowInput row : rows) {
            if (!row.hasOutcome("NORMALIZED") || row.observationId() == null) {
                continue;
            }
            QualityEvaluationInput.ObservationInput current = observationsById.get(row.observationId());
            if (current == null) {
                continue;
            }
            if (maxSeen != null && current.occurredAt().isBefore(maxSeen.occurredAt())) {
                unorderedSequenceExists = true;
                anomalies.add(anomaly(
                        input,
                        AnomalyType.UNORDERED_SEQUENCE,
                        AffectedReference.rowAndObservation(row.importRowId(), current.observationId()),
                        "Observation timestamp is earlier than a preceding normalized row"));
            }
            if (maxSeen == null || current.occurredAt().isAfter(maxSeen.occurredAt())) {
                maxSeen = current;
            }
        }
        return unorderedSequenceExists;
    }

    private int detectMissingGaps(
            QualityEvaluationInput input,
            Map<UUID, QualityEvaluationInput.ObservationInput> observationsByRowId,
            List<DataQualityAnomaly> anomalies) {
        List<QualityEvaluationInput.ObservationInput> observations = new ArrayList<>(observationsByRowId.values());
        observations.sort(Comparator
                .comparing(QualityEvaluationInput.ObservationInput::occurredAt)
                .thenComparing(QualityEvaluationInput.ObservationInput::observationId));

        int gapCount = 0;
        for (int index = 1; index < observations.size(); index++) {
            QualityEvaluationInput.ObservationInput previous = observations.get(index - 1);
            QualityEvaluationInput.ObservationInput current = observations.get(index);
            Duration gap = Duration.between(previous.occurredAt(), current.occurredAt());
            if (gap.compareTo(MISSING_GAP_THRESHOLD) > 0) {
                gapCount++;
                GapWindow gapWindow = GapWindow.of(previous.occurredAt(), current.occurredAt());
                anomalies.add(anomaly(
                        input,
                        AnomalyType.MISSING_DATA_GAP,
                        AffectedReference.gap(gapWindow),
                        "Missing data gap exceeds 15 minutes"));
            }
        }
        return gapCount;
    }

    private ScoreBreakdown score(
            QualityEvaluationInput input,
            int missingGapCount,
            boolean unorderedSequenceExists) {
        BigDecimal divisor = BigDecimal.valueOf(Math.max(input.totalRowCount(), 1));
        BigDecimal baseScore = BigDecimal.valueOf(input.normalizedRowCount())
                .divide(divisor, 4, RoundingMode.HALF_UP);
        BigDecimal gapPenalty = GAP_PENALTY_PER_GAP
                .multiply(BigDecimal.valueOf(missingGapCount))
                .min(MAX_GAP_PENALTY)
                .setScale(4, RoundingMode.HALF_UP);
        BigDecimal unorderedPenalty = unorderedSequenceExists ? UNORDERED_SEQUENCE_PENALTY : ZERO;
        BigDecimal finalScore = baseScore.subtract(gapPenalty).subtract(unorderedPenalty);
        if (finalScore.signum() < 0) {
            finalScore = ZERO;
        }
        return ScoreBreakdown.of(baseScore, gapPenalty, unorderedPenalty, finalScore);
    }

    private Map<UUID, QualityEvaluationInput.ObservationInput> observationsById(QualityEvaluationInput input) {
        Map<UUID, QualityEvaluationInput.ObservationInput> observations = new HashMap<>();
        for (QualityEvaluationInput.ObservationInput observation : input.observations()) {
            observations.put(observation.observationId(), observation);
        }
        return observations;
    }

    private Map<UUID, QualityEvaluationInput.ObservationInput> observationsByRowId(QualityEvaluationInput input) {
        Map<UUID, QualityEvaluationInput.ObservationInput> observations = new HashMap<>();
        for (QualityEvaluationInput.ObservationInput observation : input.observations()) {
            observations.put(observation.importRowId(), observation);
        }
        return observations;
    }

    private AnomalyType anomalyTypeForRejection(String rejectionReason) {
        if (rejectionReason == null || rejectionReason.isBlank()) {
            return null;
        }
        return switch (rejectionReason) {
            case "MISSING_TIMESTAMP" -> AnomalyType.MISSING_TIMESTAMP;
            case "MALFORMED_TIMESTAMP" -> AnomalyType.MALFORMED_TIMESTAMP;
            case "FUTURE_TIMESTAMP" -> AnomalyType.FUTURE_TIMESTAMP;
            case "MISSING_TEMPERATURE" -> AnomalyType.MISSING_TEMPERATURE;
            case "MALFORMED_TEMPERATURE" -> AnomalyType.MALFORMED_TEMPERATURE;
            default -> null;
        };
    }

    private String explanationFor(AnomalyType type) {
        return switch (type) {
            case MISSING_TIMESTAMP -> "Import row is missing occurred_at";
            case MALFORMED_TIMESTAMP -> "Import row has a malformed or non-UTC occurred_at";
            case FUTURE_TIMESTAMP -> "Import row timestamp is later than ingestion time plus five minutes";
            case MISSING_TEMPERATURE -> "Import row is missing temperature_c";
            case MALFORMED_TEMPERATURE -> "Import row has a malformed temperature_c";
            case DUPLICATE_OBSERVATION -> "Duplicate observation source fact was preserved but not appended";
            case UNORDERED_SEQUENCE -> "Observation timestamp is earlier than a preceding normalized row";
            case MISSING_DATA_GAP -> "Missing data gap exceeds 15 minutes";
        };
    }

    private DataQualityAnomaly anomaly(
            QualityEvaluationInput input,
            AnomalyType type,
            AffectedReference affectedReference,
            String explanation) {
        return DataQualityAnomaly.deterministic(
                input.tenantId(),
                input.shipmentId(),
                input.batchId(),
                version(),
                type,
                affectedReference,
                explanation);
    }
}
