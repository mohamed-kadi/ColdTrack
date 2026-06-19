package com.coldtrack.modules.observationsinspections.domain;

import java.math.BigDecimal;

public record TemperatureCelsius(BigDecimal value) {

    public TemperatureCelsius {
        if (value == null) {
            throw new IllegalArgumentException("Temperature Celsius is required");
        }
    }

    public static TemperatureCelsius of(BigDecimal value) {
        return new TemperatureCelsius(value);
    }
}
