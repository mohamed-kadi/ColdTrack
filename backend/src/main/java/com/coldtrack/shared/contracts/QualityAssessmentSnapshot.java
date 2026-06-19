package com.coldtrack.shared.contracts;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record QualityAssessmentSnapshot(
        UUID assessmentId,
        UUID tenantId,
        UUID shipmentId,
        UUID sourceBatchId,
        String policyVersion,
        BigDecimal confidenceScore,
        BigDecimal baseScore,
        BigDecimal gapPenalty,
        BigDecimal unorderedPenalty,
        BigDecimal finalScore,
        Instant evaluatedAt,
        List<QualityAnomalySnapshot> anomalies) {

    public QualityAssessmentSnapshot {
        anomalies = List.copyOf(anomalies);
    }

    public record QualityAnomalySnapshot(
            UUID anomalyId,
            String anomalyType,
            String affectedReferenceType,
            String affectedReferenceId,
            String explanation,
            Instant gapStart,
            Instant gapEnd) {}
}
