package com.coldtrack.modules.observationsinspections.application;

public record ParsedCsvObservationRow(
        int rowNumber,
        String rawContent,
        String occurredAtRaw,
        String temperatureCelsiusRaw,
        String sourceReference) {

    public ParsedCsvObservationRow {
        if (rowNumber <= 0) {
            throw new IllegalArgumentException("Parsed CSV row number must be positive");
        }
        if (rawContent == null) {
            throw new IllegalArgumentException("Parsed CSV raw content is required");
        }
    }
}
