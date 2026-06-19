package com.coldtrack.shared.contracts;

import java.math.BigDecimal;
import java.util.UUID;

public record ContractSnapshotTermSnapshot(
        UUID termId,
        UUID snapshotId,
        String termType,
        String sourceLabel,
        String description,
        BigDecimal minimumTemperatureCelsius,
        BigDecimal maximumTemperatureCelsius,
        String maxExcursionDuration,
        String responsiblePartyType,
        UUID responsibleParticipantId,
        String handlingRequirement,
        String clauseReference) {}
