package com.coldtrack.modules.observationsinspections.domain;

public record SourceReference(String value) {

    public SourceReference {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Source reference cannot be blank");
        }
        value = value.trim();
    }

    public static SourceReference ofNullable(String value) {
        return value == null || value.isBlank() ? null : new SourceReference(value);
    }
}
