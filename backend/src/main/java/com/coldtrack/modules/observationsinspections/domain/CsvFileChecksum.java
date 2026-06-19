package com.coldtrack.modules.observationsinspections.domain;

public record CsvFileChecksum(String value) {

    public CsvFileChecksum {
        if (value == null || !value.matches("^[0-9a-f]{64}$")) {
            throw new IllegalArgumentException("CSV file checksum must be a SHA-256 lowercase hex value");
        }
    }

    public static CsvFileChecksum of(String value) {
        return new CsvFileChecksum(value);
    }
}
