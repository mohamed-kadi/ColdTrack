package com.coldtrack.modules.diagnosis.application;

import com.coldtrack.modules.diagnosis.domain.AttributionConfidence;
import com.coldtrack.modules.diagnosis.domain.AttributionExplanation;
import com.coldtrack.modules.diagnosis.domain.DecisionTrace;
import com.coldtrack.modules.diagnosis.domain.DiagnosisOutbox;
import com.coldtrack.modules.diagnosis.domain.DiagnosisPolicyVersion;
import com.coldtrack.modules.diagnosis.domain.DiagnosticEvidenceReference;
import com.coldtrack.modules.diagnosis.domain.DiagnosticInputHash;
import com.coldtrack.modules.diagnosis.domain.DiagnosticOutcome;
import com.coldtrack.modules.diagnosis.domain.DiagnosticRuleEvaluation;
import com.coldtrack.modules.diagnosis.domain.DiagnosticRun;
import com.coldtrack.modules.diagnosis.domain.DiagnosticRunId;
import com.coldtrack.modules.diagnosis.domain.DiagnosticRunRepository;
import com.coldtrack.modules.diagnosis.domain.ResponsibilityAttribution;
import com.coldtrack.modules.diagnosis.domain.ResponsibilityPercentage;
import com.coldtrack.modules.diagnosis.domain.ResponsiblePartyType;
import com.coldtrack.modules.diagnosis.domain.Verdict;
import com.coldtrack.modules.diagnosis.domain.VerdictId;
import com.coldtrack.modules.diagnosis.domain.VerdictRepository;
import com.coldtrack.shared.events.DomainEvent;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class IssueVerdictService {

    public static final String CONSUMER_NAME = "diagnosis.DiagnosticRunCompleted";

    private final ProcessedEventRepository processedEventRepository;
    private final DiagnosticRunRepository diagnosticRunRepository;
    private final VerdictRepository verdictRepository;
    private final DiagnosisOutbox diagnosisOutbox;

    public IssueVerdictService(
            ProcessedEventRepository processedEventRepository,
            DiagnosticRunRepository diagnosticRunRepository,
            VerdictRepository verdictRepository,
            DiagnosisOutbox diagnosisOutbox) {
        this.processedEventRepository = processedEventRepository;
        this.diagnosticRunRepository = diagnosticRunRepository;
        this.verdictRepository = verdictRepository;
        this.diagnosisOutbox = diagnosisOutbox;
    }

    @Transactional
    public VerdictIssuanceResult issueVerdict(DiagnosticRunCompletedCommand command) {
        command.requireValid();
        if (!processedEventRepository.claim(command.tenantId(), CONSUMER_NAME, command.eventId(), Instant.now())) {
            return existingForDuplicate(command);
        }

        return verdictRepository.readByDiagnosticRun(command.tenantId(), DiagnosticRunId.of(command.runId()))
                .map(verdict -> VerdictIssuanceResult.alreadyIssued(VerdictView.from(verdict)))
                .orElseGet(() -> createVerdict(command));
    }

    private VerdictIssuanceResult createVerdict(DiagnosticRunCompletedCommand command) {
        DiagnosticRun run = diagnosticRunRepository.readById(command.tenantId(), DiagnosticRunId.of(command.runId()))
                .orElseThrow(() -> new NoSuchElementException("Diagnostic run not found"));
        validateCommandMatchesRun(command, run);

        VerdictId verdictId = VerdictId.forDiagnosticRun(run.id());
        ResponsibilityAttribution attribution = unknownAttribution(verdictId, run);
        Verdict verdict = Verdict.issueFrom(
                run,
                List.of(attribution),
                command.eventId(),
                Instant.now().truncatedTo(ChronoUnit.MICROS));
        List<DomainEvent> events = verdict.pullDomainEvents();
        if (!verdictRepository.append(verdict)) {
            Verdict existing = verdictRepository.readByDiagnosticRun(command.tenantId(), run.id())
                    .orElseThrow(() -> new IllegalStateException("Duplicate diagnostic run verdict is missing"));
            return VerdictIssuanceResult.alreadyIssued(VerdictView.from(existing));
        }
        diagnosisOutbox.append(events);
        return VerdictIssuanceResult.issued(VerdictView.from(verdict));
    }

    private VerdictIssuanceResult existingForDuplicate(DiagnosticRunCompletedCommand command) {
        return verdictRepository.readByDiagnosticRun(command.tenantId(), DiagnosticRunId.of(command.runId()))
                .map(verdict -> VerdictIssuanceResult.alreadyIssued(VerdictView.from(verdict)))
                .orElseThrow(() -> new IllegalStateException(
                        "DiagnosticRunCompleted was already processed but verdict is missing"));
    }

    private ResponsibilityAttribution unknownAttribution(VerdictId verdictId, DiagnosticRun run) {
        return ResponsibilityAttribution.create(
                verdictId,
                ResponsiblePartyType.UNKNOWN,
                null,
                ResponsibilityPercentage.unknown(),
                AttributionConfidence.of(confidenceFor(run.outcome())),
                AttributionExplanation.of(explanationFor(run.outcome())),
                decisionTrace(run));
    }

    private DecisionTrace decisionTrace(DiagnosticRun run) {
        List<DiagnosticEvidenceReference> evidenceReferences = run.ruleEvaluations().stream()
                .flatMap(evaluation -> evaluation.evidenceReferences().stream())
                .distinct()
                .toList();
        return DecisionTrace.of(
                evidenceReferences,
                run.ruleEvaluations().stream()
                        .map(DiagnosticRuleEvaluation::ruleId)
                        .distinct()
                        .toList());
    }

    private BigDecimal confidenceFor(DiagnosticOutcome outcome) {
        if (outcome == DiagnosticOutcome.NO_BREACH) {
            return new BigDecimal("1.000000");
        }
        if (outcome == DiagnosticOutcome.INCONCLUSIVE) {
            return new BigDecimal("0.000000");
        }
        return new BigDecimal("0.500000");
    }

    private String explanationFor(DiagnosticOutcome outcome) {
        if (outcome == DiagnosticOutcome.NO_BREACH) {
            return "No breach was detected, so no responsible party is assigned.";
        }
        if (outcome == DiagnosticOutcome.INCONCLUSIVE) {
            return "Evidence is insufficient for a defensible responsibility attribution.";
        }
        return "Breach evidence exists, but no deterministic rule identifies a responsible party.";
    }

    private void validateCommandMatchesRun(DiagnosticRunCompletedCommand command, DiagnosticRun run) {
        if (!command.tenantId().equals(run.tenantId())
                || !command.actorId().equals(run.actorId())
                || !command.shipmentId().equals(run.shipmentId())
                || !command.evidencePackageId().equals(run.evidencePackageId())
                || !command.diagnosisPolicyVersion().equals(run.policyVersion())
                || !command.diagnosticInputHash().equals(run.inputHash())
                || !command.outcome().equals(run.outcome())
                || command.ruleEvaluationCount() != run.ruleEvaluations().size()) {
            throw new IllegalArgumentException("Diagnostic run does not match triggering event");
        }
    }

    public record DiagnosticRunCompletedCommand(
            UUID eventId,
            UUID tenantId,
            UUID actorId,
            UUID runId,
            UUID shipmentId,
            UUID evidencePackageId,
            UUID correlationId,
            Instant occurredAt,
            Instant recordedAt,
            DiagnosisPolicyVersion diagnosisPolicyVersion,
            DiagnosticInputHash diagnosticInputHash,
            DiagnosticOutcome outcome,
            int ruleEvaluationCount) {

        void requireValid() {
            requireValue(eventId, "Triggering event id");
            requireValue(tenantId, "Tenant id");
            requireValue(actorId, "Actor id");
            requireValue(runId, "Diagnostic run id");
            requireValue(shipmentId, "Shipment id");
            requireValue(evidencePackageId, "Evidence package id");
            requireValue(correlationId, "Correlation id");
            requireValue(occurredAt, "Event occurredAt");
            requireValue(recordedAt, "Event recordedAt");
            requireValue(diagnosisPolicyVersion, "Diagnosis policy version");
            requireValue(diagnosticInputHash, "Diagnostic input hash");
            requireValue(outcome, "Diagnostic outcome");
            if (ruleEvaluationCount <= 0) {
                throw new IllegalArgumentException("Rule evaluation count must be positive");
            }
        }

        private static <T> T requireValue(T value, String field) {
            if (value == null) {
                throw new IllegalArgumentException(field + " is required");
            }
            return value;
        }
    }

    public record VerdictIssuanceResult(
            VerdictView verdict,
            boolean issued,
            boolean duplicateDelivery) {

        static VerdictIssuanceResult issued(VerdictView verdict) {
            return new VerdictIssuanceResult(verdict, true, false);
        }

        static VerdictIssuanceResult alreadyIssued(VerdictView verdict) {
            return new VerdictIssuanceResult(verdict, false, true);
        }
    }
}
