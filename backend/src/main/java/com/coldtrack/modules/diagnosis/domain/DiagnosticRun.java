package com.coldtrack.modules.diagnosis.domain;

import com.coldtrack.modules.diagnosis.domain.events.DiagnosticRunCompleted;
import com.coldtrack.shared.contracts.PolicyVersionSet;
import com.coldtrack.shared.events.DomainEvent;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public final class DiagnosticRun {

    private final DiagnosticRunId id;
    private final UUID tenantId;
    private final UUID shipmentId;
    private final UUID evidencePackageId;
    private final UUID contractSnapshotId;
    private final PolicyVersionSet policyVersionSet;
    private final DiagnosisPolicyVersion policyVersion;
    private final DiagnosticInputHash inputHash;
    private final DiagnosticOutcome outcome;
    private final UUID actorId;
    private final UUID correlationId;
    private final Instant completedAt;
    private final List<DiagnosticRuleEvaluation> ruleEvaluations;
    private final List<DomainEvent> domainEvents = new ArrayList<>();

    private DiagnosticRun(
            DiagnosticRunId id,
            UUID tenantId,
            UUID shipmentId,
            UUID evidencePackageId,
            UUID contractSnapshotId,
            PolicyVersionSet policyVersionSet,
            DiagnosisPolicyVersion policyVersion,
            DiagnosticInputHash inputHash,
            DiagnosticOutcome outcome,
            UUID actorId,
            UUID correlationId,
            Instant completedAt,
            List<DiagnosticRuleEvaluation> ruleEvaluations,
            boolean emitCompletedEvent) {
        this.id = requireValue(id, "Diagnostic run id");
        this.tenantId = requireValue(tenantId, "Tenant id");
        this.shipmentId = requireValue(shipmentId, "Shipment id");
        this.evidencePackageId = requireValue(evidencePackageId, "Evidence package id");
        this.contractSnapshotId = requireValue(contractSnapshotId, "Contract snapshot id");
        this.policyVersionSet = requireValue(policyVersionSet, "Policy version set");
        this.policyVersion = requireValue(policyVersion, "Diagnosis policy version");
        this.inputHash = requireValue(inputHash, "Diagnostic input hash");
        this.outcome = requireValue(outcome, "Diagnostic outcome");
        this.actorId = requireValue(actorId, "Actor id");
        this.correlationId = requireValue(correlationId, "Correlation id");
        this.completedAt = requireValue(completedAt, "Completed timestamp");
        this.ruleEvaluations = List.copyOf(ruleEvaluations == null ? List.of() : ruleEvaluations);
        validate();
        if (emitCompletedEvent) {
            domainEvents.add(DiagnosticRunCompleted.now(this));
        }
    }

    public static DiagnosticRun complete(
            DiagnosticInput input,
            DiagnosticResult result,
            UUID actorId,
            UUID correlationId,
            Instant completedAt) {
        DiagnosticInput requiredInput = requireValue(input, "Diagnostic input");
        DiagnosticResult requiredResult = requireValue(result, "Diagnostic result");
        if (requiredInput.diagnosisPolicyVersion() != requiredResult.policyVersion()) {
            throw new IllegalArgumentException("Diagnostic input and result policy versions must match");
        }
        DiagnosticInputHash inputHash = new DiagnosticInputHasher().hash(requiredInput);
        DiagnosticRunId runId = DiagnosticRunId.deterministic(
                requiredInput.tenantId(),
                requiredInput.evidencePackageId(),
                requiredResult.policyVersion(),
                inputHash);
        return new DiagnosticRun(
                runId,
                requiredInput.tenantId(),
                requiredInput.shipmentId(),
                requiredInput.evidencePackageId(),
                requiredInput.contractSnapshotId(),
                requiredInput.policyVersionSet(),
                requiredResult.policyVersion(),
                inputHash,
                requiredResult.outcome(),
                actorId,
                correlationId,
                completedAt,
                requiredResult.findings().stream()
                        .map(finding -> DiagnosticRuleEvaluation.from(runId, finding))
                        .toList(),
                true);
    }

    public static DiagnosticRun rehydrate(
            DiagnosticRunId id,
            UUID tenantId,
            UUID shipmentId,
            UUID evidencePackageId,
            UUID contractSnapshotId,
            PolicyVersionSet policyVersionSet,
            DiagnosisPolicyVersion policyVersion,
            DiagnosticInputHash inputHash,
            DiagnosticOutcome outcome,
            UUID actorId,
            UUID correlationId,
            Instant completedAt,
            List<DiagnosticRuleEvaluation> ruleEvaluations) {
        return new DiagnosticRun(
                id,
                tenantId,
                shipmentId,
                evidencePackageId,
                contractSnapshotId,
                policyVersionSet,
                policyVersion,
                inputHash,
                outcome,
                actorId,
                correlationId,
                completedAt,
                ruleEvaluations,
                false);
    }

    public List<DomainEvent> pullDomainEvents() {
        List<DomainEvent> events = List.copyOf(domainEvents);
        domainEvents.clear();
        return events;
    }

    public DiagnosticRunId id() {
        return id;
    }

    public UUID tenantId() {
        return tenantId;
    }

    public UUID shipmentId() {
        return shipmentId;
    }

    public UUID evidencePackageId() {
        return evidencePackageId;
    }

    public UUID contractSnapshotId() {
        return contractSnapshotId;
    }

    public PolicyVersionSet policyVersionSet() {
        return policyVersionSet;
    }

    public DiagnosisPolicyVersion policyVersion() {
        return policyVersion;
    }

    public DiagnosticInputHash inputHash() {
        return inputHash;
    }

    public DiagnosticOutcome outcome() {
        return outcome;
    }

    public UUID actorId() {
        return actorId;
    }

    public UUID correlationId() {
        return correlationId;
    }

    public Instant completedAt() {
        return completedAt;
    }

    public List<DiagnosticRuleEvaluation> ruleEvaluations() {
        return ruleEvaluations;
    }

    private void validate() {
        if (DiagnosisPolicyVersion.from(policyVersionSet.diagnosisPolicyVersion()) != policyVersion) {
            throw new IllegalArgumentException("PolicyVersionSet diagnosis policy version must match diagnostic run");
        }
        if (ruleEvaluations.isEmpty()) {
            throw new IllegalArgumentException("Completed diagnostic run requires rule evaluations");
        }
        for (DiagnosticRuleEvaluation evaluation : ruleEvaluations) {
            Objects.requireNonNull(evaluation, "Diagnostic rule evaluation is required");
            if (evaluation.outcome() == DiagnosticOutcome.BREACH_DETECTED && outcome != DiagnosticOutcome.BREACH_DETECTED) {
                throw new IllegalArgumentException("Breach findings require a breach diagnostic outcome");
            }
        }
    }

    private static <T> T requireValue(T value, String field) {
        if (value == null) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value;
    }
}
