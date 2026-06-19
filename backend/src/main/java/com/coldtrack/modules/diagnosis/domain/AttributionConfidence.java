package com.coldtrack.modules.diagnosis.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;

public record AttributionConfidence(BigDecimal value) {

    private static final BigDecimal ZERO = new BigDecimal("0.000000");
    private static final BigDecimal ONE = new BigDecimal("1.000000");

    public AttributionConfidence {
        if (value == null) {
            throw new IllegalArgumentException("Attribution confidence is required");
        }
        value = value.setScale(6, RoundingMode.HALF_UP);
        if (value.compareTo(ZERO) < 0 || value.compareTo(ONE) > 0) {
            throw new IllegalArgumentException("Attribution confidence must be between 0.0 and 1.0");
        }
    }

    public static AttributionConfidence of(BigDecimal value) {
        return new AttributionConfidence(value);
    }
}
