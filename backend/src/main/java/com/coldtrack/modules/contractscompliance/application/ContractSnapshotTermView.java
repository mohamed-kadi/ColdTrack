package com.coldtrack.modules.contractscompliance.application;

import com.coldtrack.modules.contractscompliance.domain.ContractSnapshotTerm;
import java.math.BigDecimal;
import java.util.UUID;

public record ContractSnapshotTermView(
        UUID termId,
        String termType,
        String sourceLabel,
        String description,
        BigDecimal minimumTemperatureCelsius,
        BigDecimal maximumTemperatureCelsius,
        String maxExcursionDuration,
        String responsiblePartyType,
        UUID responsibleParticipantId,
        String handlingRequirement,
        String clauseReference) {

    public static ContractSnapshotTermView from(ContractSnapshotTerm term) {
        return new ContractSnapshotTermView(
                term.id().value(),
                term.type().name(),
                term.sourceLabel(),
                term.description(),
                term.temperatureRange() == null ? null : term.temperatureRange().minimumTemperatureCelsius(),
                term.temperatureRange() == null ? null : term.temperatureRange().maximumTemperatureCelsius(),
                term.maxExcursionDuration() == null ? null : term.maxExcursionDuration().value().toString(),
                term.responsiblePartyRule() == null ? null : term.responsiblePartyRule().partyType().name(),
                term.responsiblePartyRule() == null ? null : term.responsiblePartyRule().participantId(),
                term.handlingRequirement(),
                term.clauseReference() == null ? null : term.clauseReference().value());
    }
}
