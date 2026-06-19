package com.coldtrack.modules.dataqualitytrust.domain;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public record QualityEvaluationResult(
        QualityPolicyVersion policyVersion,
        ConfidenceScore confidenceScore,
        ScoreBreakdown scoreBreakdown,
        List<DataQualityAnomaly> anomalies) {

    public QualityEvaluationResult {
        if (policyVersion == null || confidenceScore == null || scoreBreakdown == null || anomalies == null) {
            throw new IllegalArgumentException("Quality evaluation result requires version, score, breakdown, and anomalies");
        }
        anomalies = List.copyOf(anomalies);
    }

    public static QualityEvaluationResult of(
            QualityPolicyVersion policyVersion,
            ConfidenceScore confidenceScore,
            ScoreBreakdown scoreBreakdown,
            List<DataQualityAnomaly> anomalies) {
        return new QualityEvaluationResult(policyVersion, confidenceScore, scoreBreakdown, anomalies);
    }

    public Map<AnomalyType, Integer> anomalyCountsByType() {
        Map<AnomalyType, Integer> counts = new EnumMap<>(AnomalyType.class);
        for (DataQualityAnomaly anomaly : anomalies) {
            counts.merge(anomaly.type(), 1, Integer::sum);
        }
        return Map.copyOf(counts);
    }
}
