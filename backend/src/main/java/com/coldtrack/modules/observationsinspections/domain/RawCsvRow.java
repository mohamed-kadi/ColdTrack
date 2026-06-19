package com.coldtrack.modules.observationsinspections.domain;

public record RawCsvRow(String value) {

    public RawCsvRow {
        if (value == null) {
            throw new IllegalArgumentException("Raw CSV row is required");
        }
    }
}
