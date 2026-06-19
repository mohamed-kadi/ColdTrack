package com.coldtrack.modules.diagnosis.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;

public record ResponsibilityPercentage(BigDecimal value) {

    private static final BigDecimal ZERO = new BigDecimal("0.0000");
    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100.0000");

    public ResponsibilityPercentage {
        if (value == null) {
            throw new IllegalArgumentException("Responsibility percentage is required");
        }
        value = value.setScale(4, RoundingMode.HALF_UP);
        if (value.compareTo(ZERO) < 0 || value.compareTo(ONE_HUNDRED) > 0) {
            throw new IllegalArgumentException("Responsibility percentage must be between 0.0 and 100.0");
        }
    }

    public static ResponsibilityPercentage of(BigDecimal value) {
        return new ResponsibilityPercentage(value);
    }

    public static ResponsibilityPercentage unknown() {
        return new ResponsibilityPercentage(ONE_HUNDRED);
    }
}
