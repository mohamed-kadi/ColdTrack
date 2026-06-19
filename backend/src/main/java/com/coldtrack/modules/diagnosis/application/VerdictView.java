package com.coldtrack.modules.diagnosis.application;

import com.coldtrack.modules.diagnosis.domain.Verdict;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record VerdictView(
        UUID verdictId,
        UUID diagnosticRunId,
        UUID shipmentId,
        UUID evidencePackageId,
        String diagnosisPolicyVersion,
        String verdictType,
        Instant issuedAt,
        List<ResponsibilityAttributionView> attributions) {

    public VerdictView {
        attributions = attributions == null ? List.of() : List.copyOf(attributions);
    }

    public static VerdictView from(Verdict verdict) {
        return new VerdictView(
                verdict.id().value(),
                verdict.diagnosticRunId().value(),
                verdict.shipmentId(),
                verdict.evidencePackageId(),
                verdict.diagnosisPolicyVersion().name(),
                verdict.verdictType().name(),
                verdict.issuedAt(),
                verdict.attributions().stream()
                        .map(ResponsibilityAttributionView::from)
                        .toList());
    }
}
