package com.coldtrack.modules.contractscompliance.domain;

import java.time.Duration;

public record MaxExcursionDuration(Duration value) {

    public MaxExcursionDuration {
        if (value == null) {
            throw new IllegalArgumentException("Maximum excursion duration is required");
        }
        if (value.isNegative()) {
            throw new IllegalArgumentException("Maximum excursion duration must not be negative");
        }
    }

    public static MaxExcursionDuration of(Duration value) {
        return new MaxExcursionDuration(value);
    }
}
