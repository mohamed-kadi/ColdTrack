package com.coldtrack.modules.contractscompliance.domain;

import java.util.Objects;

public final class ContractSnapshotTerm {

    private final ContractTermId id;
    private final ContractTermType type;
    private final String sourceLabel;
    private final String description;
    private final TemperatureRange temperatureRange;
    private final MaxExcursionDuration maxExcursionDuration;
    private final ResponsiblePartyRule responsiblePartyRule;
    private final String handlingRequirement;
    private final ContractClauseReference clauseReference;

    private ContractSnapshotTerm(
            ContractTermId id,
            ContractTermType type,
            String sourceLabel,
            String description,
            TemperatureRange temperatureRange,
            MaxExcursionDuration maxExcursionDuration,
            ResponsiblePartyRule responsiblePartyRule,
            String handlingRequirement,
            ContractClauseReference clauseReference) {
        this.id = requireValue(id, "Contract term id");
        this.type = requireValue(type, "Contract term type");
        this.sourceLabel = requireText(sourceLabel, "Source label");
        this.description = requireText(description, "Description");
        this.temperatureRange = temperatureRange;
        this.maxExcursionDuration = maxExcursionDuration;
        this.responsiblePartyRule = responsiblePartyRule;
        this.handlingRequirement = trimNullable(handlingRequirement);
        this.clauseReference = clauseReference;
        validateShape();
    }

    public static ContractSnapshotTerm temperatureRange(
            String sourceLabel,
            String description,
            TemperatureRange temperatureRange,
            ContractClauseReference clauseReference) {
        return new ContractSnapshotTerm(
                ContractTermId.newId(),
                ContractTermType.TEMPERATURE_RANGE,
                sourceLabel,
                description,
                requireValue(temperatureRange, "Temperature range"),
                null,
                null,
                null,
                clauseReference);
    }

    public static ContractSnapshotTerm maxExcursionDuration(
            String sourceLabel,
            String description,
            MaxExcursionDuration maxExcursionDuration,
            ContractClauseReference clauseReference) {
        return new ContractSnapshotTerm(
                ContractTermId.newId(),
                ContractTermType.MAX_EXCURSION_DURATION,
                sourceLabel,
                description,
                null,
                requireValue(maxExcursionDuration, "Maximum excursion duration"),
                null,
                null,
                clauseReference);
    }

    public static ContractSnapshotTerm responsiblePartyRule(
            String sourceLabel,
            String description,
            ResponsiblePartyRule responsiblePartyRule,
            ContractClauseReference clauseReference) {
        return new ContractSnapshotTerm(
                ContractTermId.newId(),
                ContractTermType.RESPONSIBLE_PARTY_RULE,
                sourceLabel,
                description,
                null,
                null,
                requireValue(responsiblePartyRule, "Responsible party rule"),
                null,
                clauseReference);
    }

    public static ContractSnapshotTerm handlingRequirement(
            String sourceLabel,
            String description,
            String handlingRequirement,
            ContractClauseReference clauseReference) {
        return new ContractSnapshotTerm(
                ContractTermId.newId(),
                ContractTermType.HANDLING_REQUIREMENT,
                sourceLabel,
                description,
                null,
                null,
                null,
                requireText(handlingRequirement, "Handling requirement"),
                clauseReference);
    }

    public static ContractSnapshotTerm rehydrate(
            ContractTermId id,
            ContractTermType type,
            String sourceLabel,
            String description,
            TemperatureRange temperatureRange,
            MaxExcursionDuration maxExcursionDuration,
            ResponsiblePartyRule responsiblePartyRule,
            String handlingRequirement,
            ContractClauseReference clauseReference) {
        return new ContractSnapshotTerm(
                id,
                type,
                sourceLabel,
                description,
                temperatureRange,
                maxExcursionDuration,
                responsiblePartyRule,
                handlingRequirement,
                clauseReference);
    }

    public ContractTermId id() {
        return id;
    }

    public ContractTermType type() {
        return type;
    }

    public String sourceLabel() {
        return sourceLabel;
    }

    public String description() {
        return description;
    }

    public TemperatureRange temperatureRange() {
        return temperatureRange;
    }

    public MaxExcursionDuration maxExcursionDuration() {
        return maxExcursionDuration;
    }

    public ResponsiblePartyRule responsiblePartyRule() {
        return responsiblePartyRule;
    }

    public String handlingRequirement() {
        return handlingRequirement;
    }

    public ContractClauseReference clauseReference() {
        return clauseReference;
    }

    private void validateShape() {
        if (type == ContractTermType.TEMPERATURE_RANGE) {
            requireOnly(temperatureRange != null, maxExcursionDuration == null, responsiblePartyRule == null, handlingRequirement == null);
        } else if (type == ContractTermType.MAX_EXCURSION_DURATION) {
            requireOnly(maxExcursionDuration != null, temperatureRange == null, responsiblePartyRule == null, handlingRequirement == null);
        } else if (type == ContractTermType.RESPONSIBLE_PARTY_RULE) {
            requireOnly(responsiblePartyRule != null, temperatureRange == null, maxExcursionDuration == null, handlingRequirement == null);
        } else if (type == ContractTermType.HANDLING_REQUIREMENT) {
            requireOnly(handlingRequirement != null, temperatureRange == null, maxExcursionDuration == null, responsiblePartyRule == null);
        } else {
            throw new IllegalArgumentException("Unsupported contract term type");
        }
    }

    private void requireOnly(boolean expectedPayloadPresent, boolean firstOtherAbsent, boolean secondOtherAbsent, boolean thirdOtherAbsent) {
        if (!expectedPayloadPresent || !firstOtherAbsent || !secondOtherAbsent || !thirdOtherAbsent) {
            throw new IllegalArgumentException("Contract term payload must match its type");
        }
    }

    private static String trimNullable(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value.trim();
    }

    private static <T> T requireValue(T value, String field) {
        return Objects.requireNonNull(value, field + " is required");
    }
}
