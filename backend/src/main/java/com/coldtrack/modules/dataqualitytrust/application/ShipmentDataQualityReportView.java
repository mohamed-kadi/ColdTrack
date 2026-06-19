package com.coldtrack.modules.dataqualitytrust.application;

import com.coldtrack.modules.dataqualitytrust.domain.AnomalyType;
import com.coldtrack.modules.dataqualitytrust.domain.DataQualityAnomaly;
import com.coldtrack.modules.dataqualitytrust.domain.QualityAssessment;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record ShipmentDataQualityReportView(
        UUID assessmentId,
        UUID shipmentId,
        UUID batchId,
        String policyVersion,
        BigDecimal confidenceScore,
        BigDecimal baseScore,
        BigDecimal gapPenalty,
        BigDecimal unorderedPenalty,
        BigDecimal finalScore,
        Instant evaluatedAt,
        int anomalyCount,
        Map<String, Integer> anomalyCountsByType,
        List<DataQualityAnomalyView> anomalies) {

    public ShipmentDataQualityReportView {
        anomalyCountsByType = anomalyCountsByType == null ? Map.of() : Map.copyOf(anomalyCountsByType);
        anomalies = anomalies == null ? List.of() : List.copyOf(anomalies);
    }

    public static ShipmentDataQualityReportView from(QualityAssessment assessment) {
        List<DataQualityAnomaly> anomalies = assessment.anomalies();
        return new ShipmentDataQualityReportView(
                assessment.id(),
                assessment.shipmentId(),
                assessment.batchId(),
                assessment.policyVersion().name(),
                assessment.confidenceScore().value(),
                assessment.scoreBreakdown().baseScore(),
                assessment.scoreBreakdown().gapPenalty(),
                assessment.scoreBreakdown().unorderedPenalty(),
                assessment.scoreBreakdown().finalScore(),
                assessment.evaluatedAt(),
                anomalies.size(),
                anomalyCounts(anomalies),
                anomalies.stream()
                        .map(DataQualityAnomalyView::from)
                        .toList());
    }

    private static Map<String, Integer> anomalyCounts(List<DataQualityAnomaly> anomalies) {
        Map<AnomalyType, Integer> counts = new EnumMap<>(AnomalyType.class);
        for (DataQualityAnomaly anomaly : anomalies) {
            counts.merge(anomaly.type(), 1, Integer::sum);
        }
        Map<String, Integer> serialized = new java.util.LinkedHashMap<>();
        for (AnomalyType type : AnomalyType.values()) {
            Integer count = counts.get(type);
            if (count != null && count > 0) {
                serialized.put(type.name(), count);
            }
        }
        return Map.copyOf(serialized);
    }
}
