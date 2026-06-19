package com.coldtrack.modules.contractscompliance.domain;

import java.math.BigDecimal;

public record TemperatureRange(BigDecimal minimumTemperatureCelsius, BigDecimal maximumTemperatureCelsius) {

    public TemperatureRange {
        if (minimumTemperatureCelsius == null) {
            throw new IllegalArgumentException("Minimum temperature is required");
        }
        if (maximumTemperatureCelsius == null) {
            throw new IllegalArgumentException("Maximum temperature is required");
        }
        if (minimumTemperatureCelsius.compareTo(maximumTemperatureCelsius) > 0) {
            throw new IllegalArgumentException("Minimum temperature must be less than or equal to maximum temperature");
        }
    }

    public static TemperatureRange of(BigDecimal minimumTemperatureCelsius, BigDecimal maximumTemperatureCelsius) {
        return new TemperatureRange(minimumTemperatureCelsius, maximumTemperatureCelsius);
    }
}
