package com.coldtrack.modules.observationsinspections.domain;

public record ImportRowNumber(int value) {

    public ImportRowNumber {
        if (value <= 0) {
            throw new IllegalArgumentException("Import row number must be positive");
        }
    }

    public static ImportRowNumber of(int value) {
        return new ImportRowNumber(value);
    }
}
