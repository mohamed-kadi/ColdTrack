package com.coldtrack.modules.diagnosis.domain;

import java.util.Objects;

public final class ResponsibilityAttribution {

    private final ResponsibilityAttributionId id;
    private final VerdictId verdictId;
    private final ResponsiblePartyType responsiblePartyType;
    private final ResponsiblePartyReference responsiblePartyReference;
    private final ResponsibilityPercentage percentage;
    private final AttributionConfidence confidence;
    private final AttributionExplanation explanation;
    private final DecisionTrace decisionTrace;

    private ResponsibilityAttribution(
            ResponsibilityAttributionId id,
            VerdictId verdictId,
            ResponsiblePartyType responsiblePartyType,
            ResponsiblePartyReference responsiblePartyReference,
            ResponsibilityPercentage percentage,
            AttributionConfidence confidence,
            AttributionExplanation explanation,
            DecisionTrace decisionTrace) {
        this.verdictId = requireValue(verdictId, "Verdict id");
        this.responsiblePartyType = requireValue(responsiblePartyType, "Responsible party type");
        this.responsiblePartyReference = responsiblePartyReference;
        this.percentage = requireValue(percentage, "Responsibility percentage");
        this.confidence = requireValue(confidence, "Attribution confidence");
        this.explanation = requireValue(explanation, "Attribution explanation");
        this.decisionTrace = requireValue(decisionTrace, "Decision trace");
        this.id = requireValue(id, "Responsibility attribution id");
        validate();
    }

    public static ResponsibilityAttribution create(
            VerdictId verdictId,
            ResponsiblePartyType responsiblePartyType,
            ResponsiblePartyReference responsiblePartyReference,
            ResponsibilityPercentage percentage,
            AttributionConfidence confidence,
            AttributionExplanation explanation,
            DecisionTrace decisionTrace) {
        ResponsibilityAttributionId id = ResponsibilityAttributionId.deterministic(
                verdictId,
                responsiblePartyType,
                responsiblePartyReference,
                percentage,
                confidence,
                decisionTrace);
        return new ResponsibilityAttribution(
                id,
                verdictId,
                responsiblePartyType,
                responsiblePartyReference,
                percentage,
                confidence,
                explanation,
                decisionTrace);
    }

    public static ResponsibilityAttribution rehydrate(
            ResponsibilityAttributionId id,
            VerdictId verdictId,
            ResponsiblePartyType responsiblePartyType,
            ResponsiblePartyReference responsiblePartyReference,
            ResponsibilityPercentage percentage,
            AttributionConfidence confidence,
            AttributionExplanation explanation,
            DecisionTrace decisionTrace) {
        return new ResponsibilityAttribution(
                id,
                verdictId,
                responsiblePartyType,
                responsiblePartyReference,
                percentage,
                confidence,
                explanation,
                decisionTrace);
    }

    public boolean isKnownParty() {
        return responsiblePartyType != ResponsiblePartyType.UNKNOWN;
    }

    public ResponsibilityAttributionId id() {
        return id;
    }

    public VerdictId verdictId() {
        return verdictId;
    }

    public ResponsiblePartyType responsiblePartyType() {
        return responsiblePartyType;
    }

    public ResponsiblePartyReference responsiblePartyReference() {
        return responsiblePartyReference;
    }

    public ResponsibilityPercentage percentage() {
        return percentage;
    }

    public AttributionConfidence confidence() {
        return confidence;
    }

    public AttributionExplanation explanation() {
        return explanation;
    }

    public DecisionTrace decisionTrace() {
        return decisionTrace;
    }

    private void validate() {
        if (responsiblePartyType == ResponsiblePartyType.UNKNOWN && responsiblePartyReference != null) {
            throw new IllegalArgumentException("UNKNOWN responsibility cannot have a party reference");
        }
        if (isKnownParty()
                && (decisionTrace.evidenceReferences().isEmpty() || decisionTrace.ruleReferences().isEmpty())) {
            throw new IllegalArgumentException("Known-party attribution requires evidence and rule references");
        }
        Objects.requireNonNull(id, "Responsibility attribution id is required");
    }

    private static <T> T requireValue(T value, String field) {
        if (value == null) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value;
    }
}
