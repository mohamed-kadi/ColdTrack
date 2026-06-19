package com.coldtrack.modules.diagnosis.domain;

public record AttributionExplanation(String value) {

    public AttributionExplanation {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Attribution explanation is required");
        }
        value = value.trim();
    }

    public static AttributionExplanation of(String value) {
        return new AttributionExplanation(value);
    }
}
