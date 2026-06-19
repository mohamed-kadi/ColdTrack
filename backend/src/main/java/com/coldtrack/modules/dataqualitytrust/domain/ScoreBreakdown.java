package com.coldtrack.modules.dataqualitytrust.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;

public record ScoreBreakdown(
        BigDecimal baseScore,
        BigDecimal gapPenalty,
        BigDecimal unorderedPenalty,
        BigDecimal finalScore) {

    public ScoreBreakdown {
        baseScore = requireNonNegative(baseScore, "Base score");
        gapPenalty = requireNonNegative(gapPenalty, "Gap penalty");
        unorderedPenalty = requireNonNegative(unorderedPenalty, "Unordered penalty");
        finalScore = requireNonNegative(finalScore, "Final score");
        ConfidenceScore.of(finalScore);
    }

    public static ScoreBreakdown of(
            BigDecimal baseScore,
            BigDecimal gapPenalty,
            BigDecimal unorderedPenalty,
            BigDecimal finalScore) {
        return new ScoreBreakdown(baseScore, gapPenalty, unorderedPenalty, finalScore);
    }

    private static BigDecimal requireNonNegative(BigDecimal value, String field) {
        if (value == null) {
            throw new IllegalArgumentException(field + " is required");
        }
        value = value.setScale(4, RoundingMode.HALF_UP);
        if (value.signum() < 0) {
            throw new IllegalArgumentException(field + " cannot be negative");
        }
        return value;
    }
}
