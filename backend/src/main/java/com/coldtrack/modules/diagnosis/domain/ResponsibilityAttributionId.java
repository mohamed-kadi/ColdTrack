package com.coldtrack.modules.diagnosis.domain;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

public record ResponsibilityAttributionId(UUID value) {

    public ResponsibilityAttributionId {
        if (value == null) {
            throw new IllegalArgumentException("Responsibility attribution id is required");
        }
    }

    public static ResponsibilityAttributionId deterministic(
            VerdictId verdictId,
            ResponsiblePartyType partyType,
            ResponsiblePartyReference partyReference,
            ResponsibilityPercentage percentage,
            AttributionConfidence confidence,
            DecisionTrace decisionTrace) {
        if (verdictId == null
                || partyType == null
                || percentage == null
                || confidence == null
                || decisionTrace == null) {
            throw new IllegalArgumentException("Responsibility attribution deterministic identity inputs are required");
        }
        String key = verdictId.value() + "|" + partyType.name() + "|"
                + (partyReference == null ? "" : partyReference.value()) + "|"
                + percentage.value() + "|" + confidence.value() + "|" + decisionTrace.canonicalKey();
        return new ResponsibilityAttributionId(UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8)));
    }

    public static ResponsibilityAttributionId of(UUID value) {
        return new ResponsibilityAttributionId(value);
    }
}
