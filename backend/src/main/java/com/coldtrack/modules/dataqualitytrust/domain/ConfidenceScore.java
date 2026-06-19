package com.coldtrack.modules.dataqualitytrust.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;

public record ConfidenceScore(BigDecimal value) {

    private static final BigDecimal ZERO = new BigDecimal("0.0000");
    private static final BigDecimal ONE = new BigDecimal("1.0000");

    public ConfidenceScore {
        if (value == null) {
            throw new IllegalArgumentException("Confidence score is required");
        }
        value = value.setScale(4, RoundingMode.HALF_UP);
        if (value.compareTo(ZERO) < 0 || value.compareTo(ONE) > 0) {
            throw new IllegalArgumentException("Confidence score must be between 0.0 and 1.0");
        }
    }

    public static ConfidenceScore of(BigDecimal value) {
        return new ConfidenceScore(value);
    }

    public static ConfidenceScore zero() {
        return new ConfidenceScore(ZERO);
    }
}
