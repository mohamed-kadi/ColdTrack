package com.coldtrack.modules.dataqualitytrust.domain;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

public record DataQualityAnomaly(
        UUID id,
        UUID tenantId,
        UUID shipmentId,
        UUID batchId,
        QualityPolicyVersion policyVersion,
        AnomalyType type,
        AffectedReference affectedReference,
        String explanation) {

    public DataQualityAnomaly {
        requireValue(id, "Data quality anomaly id");
        requireValue(tenantId, "Tenant id");
        requireValue(shipmentId, "Shipment id");
        requireValue(batchId, "Observation import batch id");
        requireValue(policyVersion, "Quality policy version");
        requireValue(type, "Anomaly type");
        requireValue(affectedReference, "Affected reference");
        explanation = requireText(explanation, "Anomaly explanation");
    }

    public static DataQualityAnomaly deterministic(
            UUID tenantId,
            UUID shipmentId,
            UUID batchId,
            QualityPolicyVersion policyVersion,
            AnomalyType type,
            AffectedReference affectedReference,
            String explanation) {
        requireValue(tenantId, "Tenant id");
        requireValue(shipmentId, "Shipment id");
        requireValue(batchId, "Observation import batch id");
        requireValue(policyVersion, "Quality policy version");
        requireValue(type, "Anomaly type");
        requireValue(affectedReference, "Affected reference");
        String key = tenantId + "|" + shipmentId + "|" + batchId + "|" + policyVersion.name()
                + "|" + type.name() + "|" + affectedReference.deterministicKey() + "|" + explanation;
        return new DataQualityAnomaly(
                UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8)),
                tenantId,
                shipmentId,
                batchId,
                policyVersion,
                type,
                affectedReference,
                explanation);
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value.trim();
    }

    private static <T> T requireValue(T value, String field) {
        if (value == null) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value;
    }
}
