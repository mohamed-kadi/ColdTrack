package com.coldtrack.modules.dataqualitytrust.domain.events;

import com.coldtrack.modules.dataqualitytrust.domain.AffectedReference;
import com.coldtrack.modules.dataqualitytrust.domain.DataQualityAnomaly;
import com.coldtrack.modules.dataqualitytrust.domain.QualityPolicyVersion;
import com.coldtrack.shared.events.DomainEvent;
import java.time.Instant;
import java.util.UUID;

public record DataQualityAnomalyDetected(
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
        UUID anomalyId,
        String anomalyType,
        AffectedReference affectedReference,
        String explanation) implements DomainEvent {

    public static DataQualityAnomalyDetected now(
            UUID assessmentId,
            UUID tenantId,
            UUID actorId,
            UUID correlationId,
            UUID causationId,
            UUID shipmentId,
            UUID batchId,
            QualityPolicyVersion policyVersion,
            DataQualityAnomaly anomaly,
            Instant evaluatedAt) {
        return new DataQualityAnomalyDetected(
                UUID.randomUUID(),
                "DataQualityAnomalyDetected",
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
                requireValue(anomaly, "Data quality anomaly").id(),
                anomaly.type().name(),
                anomaly.affectedReference(),
                anomaly.explanation());
    }

    private static <T> T requireValue(T value, String field) {
        if (value == null) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value;
    }
}
