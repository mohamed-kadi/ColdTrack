package com.coldtrack.modules.observationsinspections.domain;

import java.time.Instant;
import java.util.UUID;

public class Observation {

    private final UUID id;
    private final UUID tenantId;
    private final UUID shipmentId;
    private final UUID batchId;
    private final UUID importRowId;
    private final ObservationType type;
    private final TemperatureCelsius temperatureCelsius;
    private final ObservationSource source;
    private final SourceReference sourceReference;
    private final Instant occurredAt;
    private final Instant recordedAt;
    private final UUID supersededObservationId;

    private Observation(
            UUID id,
            UUID tenantId,
            UUID shipmentId,
            UUID batchId,
            UUID importRowId,
            ObservationType type,
            TemperatureCelsius temperatureCelsius,
            ObservationSource source,
            SourceReference sourceReference,
            Instant occurredAt,
            Instant recordedAt,
            UUID supersededObservationId) {
        this.id = requireValue(id, "Observation id");
        this.tenantId = requireValue(tenantId, "Tenant id");
        this.shipmentId = requireValue(shipmentId, "Shipment id");
        this.batchId = requireValue(batchId, "Observation import batch id");
        this.importRowId = requireValue(importRowId, "Import row id");
        this.type = requireValue(type, "Observation type");
        this.temperatureCelsius = requireValue(temperatureCelsius, "Temperature Celsius");
        this.source = requireValue(source, "Observation source");
        this.sourceReference = sourceReference;
        this.occurredAt = requireValue(occurredAt, "Observation occurredAt");
        this.recordedAt = requireValue(recordedAt, "Observation recordedAt");
        this.supersededObservationId = supersededObservationId;

        if (this.type != ObservationType.TEMPERATURE) {
            throw new IllegalArgumentException("Sprint 2 supports temperature observations only");
        }
        if (this.source != ObservationSource.CSV_IMPORT) {
            throw new IllegalArgumentException("Sprint 2 supports CSV import observations only");
        }
    }

    public static Observation csvTemperature(
            UUID tenantId,
            UUID shipmentId,
            UUID batchId,
            UUID importRowId,
            TemperatureCelsius temperatureCelsius,
            SourceReference sourceReference,
            Instant occurredAt,
            Instant recordedAt) {
        return new Observation(
                UUID.randomUUID(),
                tenantId,
                shipmentId,
                batchId,
                importRowId,
                ObservationType.TEMPERATURE,
                temperatureCelsius,
                ObservationSource.CSV_IMPORT,
                sourceReference,
                occurredAt,
                recordedAt,
                null);
    }

    public static Observation rehydrate(
            UUID id,
            UUID tenantId,
            UUID shipmentId,
            UUID batchId,
            UUID importRowId,
            TemperatureCelsius temperatureCelsius,
            SourceReference sourceReference,
            Instant occurredAt,
            Instant recordedAt,
            UUID supersededObservationId) {
        return new Observation(
                id,
                tenantId,
                shipmentId,
                batchId,
                importRowId,
                ObservationType.TEMPERATURE,
                temperatureCelsius,
                ObservationSource.CSV_IMPORT,
                sourceReference,
                occurredAt,
                recordedAt,
                supersededObservationId);
    }

    public UUID id() {
        return id;
    }

    public UUID tenantId() {
        return tenantId;
    }

    public UUID shipmentId() {
        return shipmentId;
    }

    public UUID batchId() {
        return batchId;
    }

    public UUID importRowId() {
        return importRowId;
    }

    public ObservationType type() {
        return type;
    }

    public TemperatureCelsius temperatureCelsius() {
        return temperatureCelsius;
    }

    public ObservationSource source() {
        return source;
    }

    public SourceReference sourceReference() {
        return sourceReference;
    }

    public Instant occurredAt() {
        return occurredAt;
    }

    public Instant recordedAt() {
        return recordedAt;
    }

    public UUID supersededObservationId() {
        return supersededObservationId;
    }

    private static <T> T requireValue(T value, String field) {
        if (value == null) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value;
    }
}
