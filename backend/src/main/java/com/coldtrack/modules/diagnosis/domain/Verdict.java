package com.coldtrack.modules.diagnosis.domain;

import com.coldtrack.modules.diagnosis.domain.events.ResponsibilityAttributed;
import com.coldtrack.modules.diagnosis.domain.events.VerdictIssued;
import com.coldtrack.shared.events.DomainEvent;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public final class Verdict {

    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100.0000");

    private final VerdictId id;
    private final UUID tenantId;
    private final UUID shipmentId;
    private final DiagnosticRunId diagnosticRunId;
    private final UUID evidencePackageId;
    private final DiagnosisPolicyVersion diagnosisPolicyVersion;
    private final VerdictType verdictType;
    private final UUID actorId;
    private final UUID correlationId;
    private final UUID causationId;
    private final Instant issuedAt;
    private final List<ResponsibilityAttribution> attributions;
    private final List<DomainEvent> domainEvents = new ArrayList<>();

    private Verdict(
            VerdictId id,
            UUID tenantId,
            UUID shipmentId,
            DiagnosticRunId diagnosticRunId,
            UUID evidencePackageId,
            DiagnosisPolicyVersion diagnosisPolicyVersion,
            VerdictType verdictType,
            UUID actorId,
            UUID correlationId,
            UUID causationId,
            Instant issuedAt,
            List<ResponsibilityAttribution> attributions,
            boolean emitEvents) {
        this.id = requireValue(id, "Verdict id");
        this.tenantId = requireValue(tenantId, "Tenant id");
        this.shipmentId = requireValue(shipmentId, "Shipment id");
        this.diagnosticRunId = requireValue(diagnosticRunId, "Diagnostic run id");
        this.evidencePackageId = requireValue(evidencePackageId, "Evidence package id");
        this.diagnosisPolicyVersion = requireValue(diagnosisPolicyVersion, "Diagnosis policy version");
        this.verdictType = requireValue(verdictType, "Verdict type");
        this.actorId = requireValue(actorId, "Actor id");
        this.correlationId = requireValue(correlationId, "Correlation id");
        this.causationId = causationId;
        this.issuedAt = requireValue(issuedAt, "Issued timestamp");
        this.attributions = List.copyOf(attributions == null ? List.of() : attributions);
        validate();
        if (emitEvents) {
            this.attributions.forEach(attribution ->
                    domainEvents.add(ResponsibilityAttributed.from(this, attribution)));
            domainEvents.add(VerdictIssued.from(this));
        }
    }

    public static Verdict issueFrom(
            DiagnosticRun diagnosticRun,
            List<ResponsibilityAttribution> attributions,
            UUID causationId,
            Instant issuedAt) {
        DiagnosticRun run = requireValue(diagnosticRun, "Diagnostic run");
        VerdictType verdictType = deriveVerdictType(run, attributions);
        return new Verdict(
                VerdictId.forDiagnosticRun(run.id()),
                run.tenantId(),
                run.shipmentId(),
                run.id(),
                run.evidencePackageId(),
                run.policyVersion(),
                verdictType,
                run.actorId(),
                run.correlationId(),
                causationId,
                issuedAt,
                attributions,
                true);
    }

    public static Verdict rehydrate(
            VerdictId id,
            UUID tenantId,
            UUID shipmentId,
            DiagnosticRunId diagnosticRunId,
            UUID evidencePackageId,
            DiagnosisPolicyVersion diagnosisPolicyVersion,
            VerdictType verdictType,
            UUID actorId,
            UUID correlationId,
            UUID causationId,
            Instant issuedAt,
            List<ResponsibilityAttribution> attributions) {
        return new Verdict(
                id,
                tenantId,
                shipmentId,
                diagnosticRunId,
                evidencePackageId,
                diagnosisPolicyVersion,
                verdictType,
                actorId,
                correlationId,
                causationId,
                issuedAt,
                attributions,
                false);
    }

    public List<DomainEvent> pullDomainEvents() {
        List<DomainEvent> events = List.copyOf(domainEvents);
        domainEvents.clear();
        return events;
    }

    public VerdictId id() {
        return id;
    }

    public UUID tenantId() {
        return tenantId;
    }

    public UUID shipmentId() {
        return shipmentId;
    }

    public DiagnosticRunId diagnosticRunId() {
        return diagnosticRunId;
    }

    public UUID evidencePackageId() {
        return evidencePackageId;
    }

    public DiagnosisPolicyVersion diagnosisPolicyVersion() {
        return diagnosisPolicyVersion;
    }

    public VerdictType verdictType() {
        return verdictType;
    }

    public UUID actorId() {
        return actorId;
    }

    public UUID correlationId() {
        return correlationId;
    }

    public UUID causationId() {
        return causationId;
    }

    public Instant issuedAt() {
        return issuedAt;
    }

    public List<ResponsibilityAttribution> attributions() {
        return attributions;
    }

    private void validate() {
        if (!id.equals(VerdictId.forDiagnosticRun(diagnosticRunId))) {
            throw new IllegalArgumentException("Verdict id must be deterministic for the diagnostic run");
        }
        if (attributions.isEmpty()) {
            throw new IllegalArgumentException("Verdict requires at least one responsibility attribution");
        }
        BigDecimal total = attributions.stream()
                .map(attribution -> {
                    Objects.requireNonNull(attribution, "Responsibility attribution is required");
                    if (!attribution.verdictId().equals(id)) {
                        throw new IllegalArgumentException("Responsibility attribution must belong to verdict");
                    }
                    return attribution.percentage().value();
                })
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (total.compareTo(ONE_HUNDRED) != 0) {
            throw new IllegalArgumentException("Responsibility attribution percentages must total 100.0000");
        }
        boolean hasKnownParty = attributions.stream().anyMatch(ResponsibilityAttribution::isKnownParty);
        if (verdictType == VerdictType.BREACH_ATTRIBUTED && !hasKnownParty) {
            throw new IllegalArgumentException("Breach-attributed verdict requires a known-party attribution");
        }
        if (verdictType != VerdictType.BREACH_ATTRIBUTED && hasKnownParty) {
            throw new IllegalArgumentException("Known-party attribution is allowed only for breach-attributed verdicts");
        }
    }

    private static VerdictType deriveVerdictType(
            DiagnosticRun run,
            List<ResponsibilityAttribution> attributions) {
        boolean hasKnownParty = attributions != null
                && attributions.stream()
                        .filter(Objects::nonNull)
                        .anyMatch(ResponsibilityAttribution::isKnownParty);
        if (run.outcome() == DiagnosticOutcome.BREACH_DETECTED && hasKnownParty) {
            return VerdictType.BREACH_ATTRIBUTED;
        }
        if (run.outcome() == DiagnosticOutcome.NO_BREACH) {
            return VerdictType.NO_BREACH;
        }
        return VerdictType.INCONCLUSIVE;
    }

    private static <T> T requireValue(T value, String field) {
        if (value == null) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value;
    }
}
