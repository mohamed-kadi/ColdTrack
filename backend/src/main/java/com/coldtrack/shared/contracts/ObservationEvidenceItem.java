package com.coldtrack.shared.contracts;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record ObservationEvidenceItem(
        UUID observationId,
        UUID importBatchId,
        UUID importRowId,
        String type,
        BigDecimal temperatureCelsius,
        String source,
        String sourceReference,
        Instant occurredAt,
        Instant recordedAt) {}
