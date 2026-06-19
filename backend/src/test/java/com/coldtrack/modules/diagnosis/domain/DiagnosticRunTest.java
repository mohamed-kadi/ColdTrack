package com.coldtrack.modules.diagnosis.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.coldtrack.modules.diagnosis.domain.events.DiagnosticRunCompleted;
import com.coldtrack.shared.contracts.EvidencePackageSnapshot;
import com.coldtrack.shared.contracts.PolicyVersionSet;
import com.coldtrack.shared.events.DomainEvent;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DiagnosticRunTest {

    private static final UUID ACTOR_ID = UUID.fromString("00000000-0000-0000-0000-000000000501");
    private static final UUID CORRELATION_ID = UUID.fromString("00000000-0000-0000-0000-000000000502");
    private static final Instant COMPLETED_AT = Instant.parse("2026-06-01T12:30:00Z");

    @Test
    void completedRunRecordsPolicyVersionsInputHashAndCompletionEvent() {
        DiagnosticInput input = DiagnosticInput.from(evidencePackageSnapshot());
        DiagnosticResult result = new DiagnosisPolicyV1().evaluate(input);

        DiagnosticRun run = DiagnosticRun.complete(input, result, ACTOR_ID, CORRELATION_ID, COMPLETED_AT);

        assertThat(run.policyVersionSet()).isEqualTo(input.policyVersionSet());
        assertThat(run.inputHash()).isEqualTo(new DiagnosticInputHasher().hash(input));
        assertThat(run.outcome()).isEqualTo(result.outcome());
        assertThat(run.ruleEvaluations()).hasSameSizeAs(result.findings());

        List<DomainEvent> events = run.pullDomainEvents();
        assertThat(events).hasSize(1);
        assertThat(events.get(0)).isInstanceOf(DiagnosticRunCompleted.class);
        DiagnosticRunCompleted event = (DiagnosticRunCompleted) events.get(0);
        assertThat(event.eventId()).isNotNull();
        assertThat(event.eventType()).isEqualTo("DiagnosticRunCompleted");
        assertThat(event.eventVersion()).isEqualTo(1);
        assertThat(event.tenantId()).isEqualTo(run.tenantId());
        assertThat(event.actorId()).isEqualTo(ACTOR_ID);
        assertThat(event.aggregateId()).isEqualTo(run.id().value());
        assertThat(event.correlationId()).isEqualTo(CORRELATION_ID);
        assertThat(event.causationId()).isNull();
        assertThat(event.occurredAt()).isEqualTo(COMPLETED_AT);
        assertThat(event.recordedAt()).isNotNull();
        assertThat(event.policyVersionSet()).isEqualTo(input.policyVersionSet());
        assertThat(event.diagnosticInputHash()).isEqualTo(run.inputHash().value());
        assertThat(event.ruleEvaluationCount()).isEqualTo(run.ruleEvaluations().size());
        assertThat(run.pullDomainEvents()).isEmpty();
    }

    @Test
    void completedRunRejectsMismatchedPolicyVersionSet() {
        DiagnosticInput input = new DiagnosticInput(
                evidencePackageSnapshot().packageId(),
                evidencePackageSnapshot().tenantId(),
                evidencePackageSnapshot().shipmentId(),
                evidencePackageSnapshot().version(),
                evidencePackageSnapshot().contractSnapshotId(),
                new PolicyVersionSet(7, "QUALITY_POLICY_V1", "EVIDENCE_MANIFEST_POLICY_V1", "DIAGNOSIS_POLICY_V2"),
                evidencePackageSnapshot().manifestChecksum(),
                evidencePackageSnapshot().manifestItemCount(),
                evidencePackageSnapshot().sealedAt(),
                DiagnosticInput.from(evidencePackageSnapshot()).evidenceReferences());
        DiagnosticResult result = new DiagnosticResult(
                DiagnosisPolicyVersion.DIAGNOSIS_POLICY_V1,
                DiagnosticOutcome.NO_BREACH,
                List.of(DiagnosticFinding.of(
                        "TEST_RULE",
                        DiagnosticRuleResult.PASSED,
                        DiagnosticOutcome.NO_BREACH,
                        "Test finding",
                        List.of(input.packageReference()))));

        assertThatThrownBy(() -> DiagnosticRun.complete(input, result, ACTOR_ID, CORRELATION_ID, COMPLETED_AT))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rehydratedRunDoesNotEmitCompletionEvent() {
        DiagnosticInput input = DiagnosticInput.from(evidencePackageSnapshot());
        DiagnosticResult result = new DiagnosisPolicyV1().evaluate(input);
        DiagnosticRun completed = DiagnosticRun.complete(input, result, ACTOR_ID, CORRELATION_ID, COMPLETED_AT);

        DiagnosticRun rehydrated = DiagnosticRun.rehydrate(
                completed.id(),
                completed.tenantId(),
                completed.shipmentId(),
                completed.evidencePackageId(),
                completed.contractSnapshotId(),
                completed.policyVersionSet(),
                completed.policyVersion(),
                completed.inputHash(),
                completed.outcome(),
                completed.actorId(),
                completed.correlationId(),
                completed.completedAt(),
                completed.ruleEvaluations());

        assertThat(rehydrated.pullDomainEvents()).isEmpty();
    }

    private EvidencePackageSnapshot evidencePackageSnapshot() {
        return DiagnosticInputHasherTest.snapshot(List.of(
                DiagnosticInputHasherTest.contractItem(),
                DiagnosticInputHasherTest.qualityItem(),
                DiagnosticInputHasherTest.observationItem(),
                DiagnosticInputHasherTest.custodyItem()));
    }
}
