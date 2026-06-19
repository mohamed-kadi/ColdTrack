package com.coldtrack.modules.diagnosis.application;

import com.coldtrack.modules.diagnosis.domain.DiagnosticRun;
import com.coldtrack.shared.contracts.PolicyVersionSet;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record DiagnosticRunView(
        UUID runId,
        UUID shipmentId,
        UUID evidencePackageId,
        UUID contractSnapshotId,
        PolicyVersionSet policyVersionSet,
        String diagnosisPolicyVersion,
        String diagnosticInputHash,
        String outcome,
        Instant completedAt,
        List<DiagnosticRuleEvaluationView> ruleEvaluations) {

    public DiagnosticRunView {
        ruleEvaluations = ruleEvaluations == null ? List.of() : List.copyOf(ruleEvaluations);
    }

    public static DiagnosticRunView from(DiagnosticRun diagnosticRun) {
        return new DiagnosticRunView(
                diagnosticRun.id().value(),
                diagnosticRun.shipmentId(),
                diagnosticRun.evidencePackageId(),
                diagnosticRun.contractSnapshotId(),
                diagnosticRun.policyVersionSet(),
                diagnosticRun.policyVersion().name(),
                diagnosticRun.inputHash().value(),
                diagnosticRun.outcome().name(),
                diagnosticRun.completedAt(),
                diagnosticRun.ruleEvaluations().stream()
                        .map(DiagnosticRuleEvaluationView::from)
                        .toList());
    }
}
