package com.coldtrack.modules.observationsinspections.domain;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Set;
import java.util.UUID;

public class ObservationNormalizer {

    private static final Duration FUTURE_TOLERANCE = Duration.ofMinutes(5);

    public ObservationNormalizationResult normalize(
            UUID tenantId,
            UUID shipmentId,
            UUID batchId,
            int rowNumber,
            String rawContent,
            String occurredAtRaw,
            String temperatureCelsiusRaw,
            String sourceReferenceRaw,
            Instant recordedAt,
            Set<ObservationSourceFactKey> knownSourceFacts) {
        UUID importRowId = UUID.randomUUID();
        ImportRowNumber importRowNumber = ImportRowNumber.of(rowNumber);
        RawCsvRow rawCsvRow = new RawCsvRow(rawContent);
        SourceReference sourceReference = SourceReference.ofNullable(sourceReferenceRaw);
        Set<ObservationSourceFactKey> sourceFacts = knownSourceFacts == null ? Set.of() : knownSourceFacts;

        Instant occurredAt = parseOccurredAt(occurredAtRaw);
        if (occurredAt == null) {
            return rejected(
                    importRowId,
                    tenantId,
                    batchId,
                    importRowNumber,
                    rawCsvRow,
                    occurredAtRaw,
                    temperatureCelsiusRaw,
                    sourceReference,
                    missingOrMalformedTimestamp(occurredAtRaw));
        }

        if (recordedAt == null) {
            throw new IllegalArgumentException("RecordedAt is required");
        }
        if (occurredAt.isAfter(recordedAt.plus(FUTURE_TOLERANCE))) {
            return rejected(
                    importRowId,
                    tenantId,
                    batchId,
                    importRowNumber,
                    rawCsvRow,
                    occurredAtRaw,
                    temperatureCelsiusRaw,
                    sourceReference,
                    ImportRejectionReason.FUTURE_TIMESTAMP);
        }

        TemperatureCelsius temperatureCelsius = parseTemperature(temperatureCelsiusRaw);
        if (temperatureCelsius == null) {
            return rejected(
                    importRowId,
                    tenantId,
                    batchId,
                    importRowNumber,
                    rawCsvRow,
                    occurredAtRaw,
                    temperatureCelsiusRaw,
                    sourceReference,
                    missingOrMalformedTemperature(temperatureCelsiusRaw));
        }

        ObservationSourceFactKey sourceFactKey = null;
        if (sourceReference != null) {
            sourceFactKey = new ObservationSourceFactKey(tenantId, shipmentId, occurredAt, sourceReference);
            if (sourceFacts.contains(sourceFactKey)) {
                return ObservationNormalizationResult.duplicate(ObservationImportRow.duplicate(
                        importRowId,
                        tenantId,
                        batchId,
                        importRowNumber,
                        rawCsvRow,
                        occurredAtRaw,
                        temperatureCelsiusRaw,
                        sourceReference), sourceFactKey);
            }
        }

        Observation observation = Observation.csvTemperature(
                tenantId,
                shipmentId,
                batchId,
                importRowId,
                temperatureCelsius,
                sourceReference,
                occurredAt,
                recordedAt);
        ObservationImportRow importRow = ObservationImportRow.normalized(
                importRowId,
                tenantId,
                batchId,
                importRowNumber,
                rawCsvRow,
                occurredAtRaw,
                temperatureCelsiusRaw,
                sourceReference,
                observation.id());
        return ObservationNormalizationResult.normalized(importRow, observation, sourceFactKey);
    }

    private ObservationNormalizationResult rejected(
            UUID importRowId,
            UUID tenantId,
            UUID batchId,
            ImportRowNumber rowNumber,
            RawCsvRow rawContent,
            String occurredAtRaw,
            String temperatureCelsiusRaw,
            SourceReference sourceReference,
            ImportRejectionReason reason) {
        return ObservationNormalizationResult.rejected(ObservationImportRow.rejected(
                importRowId,
                tenantId,
                batchId,
                rowNumber,
                rawContent,
                occurredAtRaw,
                temperatureCelsiusRaw,
                sourceReference,
                reason));
    }

    private Instant parseOccurredAt(String occurredAtRaw) {
        if (occurredAtRaw == null || occurredAtRaw.isBlank()) {
            return null;
        }
        try {
            OffsetDateTime parsed = OffsetDateTime.parse(occurredAtRaw.trim(), DateTimeFormatter.ISO_OFFSET_DATE_TIME);
            if (!parsed.getOffset().equals(ZoneOffset.UTC)) {
                return null;
            }
            return parsed.toInstant();
        } catch (DateTimeParseException exception) {
            return null;
        }
    }

    private TemperatureCelsius parseTemperature(String temperatureCelsiusRaw) {
        if (temperatureCelsiusRaw == null || temperatureCelsiusRaw.isBlank()) {
            return null;
        }
        try {
            return TemperatureCelsius.of(new BigDecimal(temperatureCelsiusRaw.trim()));
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private ImportRejectionReason missingOrMalformedTimestamp(String occurredAtRaw) {
        return occurredAtRaw == null || occurredAtRaw.isBlank()
                ? ImportRejectionReason.MISSING_TIMESTAMP
                : ImportRejectionReason.MALFORMED_TIMESTAMP;
    }

    private ImportRejectionReason missingOrMalformedTemperature(String temperatureCelsiusRaw) {
        return temperatureCelsiusRaw == null || temperatureCelsiusRaw.isBlank()
                ? ImportRejectionReason.MISSING_TEMPERATURE
                : ImportRejectionReason.MALFORMED_TEMPERATURE;
    }
}
