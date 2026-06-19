package com.coldtrack.modules.dataqualitytrust.domain;

import java.time.Duration;
import java.time.Instant;

public record GapWindow(
        Instant start,
        Instant end,
        Duration duration) {

    public GapWindow {
        if (start == null || end == null || duration == null) {
            throw new IllegalArgumentException("Gap window start, end, and duration are required");
        }
        if (!end.isAfter(start)) {
            throw new IllegalArgumentException("Gap window end must be after start");
        }
        if (duration.isZero() || duration.isNegative()) {
            throw new IllegalArgumentException("Gap duration must be positive");
        }
        if (!Duration.between(start, end).equals(duration)) {
            throw new IllegalArgumentException("Gap duration must match start and end");
        }
    }

    public static GapWindow of(Instant start, Instant end) {
        return new GapWindow(start, end, Duration.between(start, end));
    }
}
