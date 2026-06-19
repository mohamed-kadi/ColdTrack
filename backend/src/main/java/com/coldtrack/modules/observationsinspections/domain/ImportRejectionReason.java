package com.coldtrack.modules.observationsinspections.domain;

public enum ImportRejectionReason {
    MISSING_REQUIRED_HEADER,
    EMPTY_ROW,
    MISSING_TIMESTAMP,
    MALFORMED_TIMESTAMP,
    FUTURE_TIMESTAMP,
    MISSING_TEMPERATURE,
    MALFORMED_TEMPERATURE
}
