package com.coldtrack.modules.dataqualitytrust.domain.events;

import com.coldtrack.modules.dataqualitytrust.domain.AnomalyType;
import com.coldtrack.modules.dataqualitytrust.domain.ConfidenceScore;
import com.coldtrack.modules.dataqualitytrust.domain.QualityPolicyVersion;
import com.coldtrack.modules.dataqualitytrust.domain.ScoreBreakdown;
import com.coldtrack.shared.events.DomainEvent;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public record QualityAssessmentCompleted(
        UUID eventId,
        String eventType,
        int eventVersion,
        UUID tenantId,
        UUID actorId,
        UUID aggregateId,
        UUID correlationId,
        UUID causationId,
        Instant occurredAt,
        Instant recordedAt,
        UUID assessmentId,
        UUID shipmentId,
        UUID batchId,
        String policyVersion,
        BigDecimal confidenceScore,
        ScoreBreakdown scoreBreakdown,
        int anomalyCount,
        Map<String, Integer> anomalyCountsByType) implements DomainEvent {

    public QualityAssessmentCompleted {
        anomalyCountsByType = Map.copyOf(anomalyCountsByType);
    }

    public static QualityAssessmentCompleted now(
            UUID assessmentId,
            UUID tenantId,
            UUID actorId,
            UUID correlationId,
            UUID causationId,
            UUID shipmentId,
            UUID batchId,
            QualityPolicyVersion policyVersion,
            ConfidenceScore confidenceScore,
            ScoreBreakdown scoreBreakdown,
            Map<AnomalyType, Integer> anomalyCountsByType,
            Instant evaluatedAt) {
        Map<String, Integer> serializedCounts = serializeCounts(anomalyCountsByType);
        return new QualityAssessmentCompleted(
                UUID.randomUUID(),
                "QualityAssessmentCompleted",
                1,
                requireValue(tenantId, "Tenant id"),
                requireValue(actorId, "Actor id"),
                requireValue(assessmentId, "Assessment id"),
                requireValue(correlationId, "Correlation id"),
                requireValue(causationId, "Causation id"),
                requireValue(evaluatedAt, "Evaluated timestamp"),
                Instant.now(),
                assessmentId,
                requireValue(shipmentId, "Shipment id"),
                requireValue(batchId, "Observation import batch id"),
                requireValue(policyVersion, "Quality policy version").name(),
                requireValue(confidenceScore, "Confidence score").value(),
                requireValue(scoreBreakdown, "Score breakdown"),
                serializedCounts.values().stream().mapToInt(Integer::intValue).sum(),
                serializedCounts);
    }

    private static Map<String, Integer> serializeCounts(Map<AnomalyType, Integer> counts) {
        Map<AnomalyType, Integer> safeCounts = counts == null ? Map.of() : counts;
        Map<String, Integer> serialized = new LinkedHashMap<>();
        for (AnomalyType type : AnomalyType.values()) {
            Integer count = safeCounts.get(type);
            if (count != null && count > 0) {
                serialized.put(type.name(), count);
            }
        }
        return Map.copyOf(serialized);
    }

    private static <T> T requireValue(T value, String field) {
        if (value == null) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value;
    }
}
