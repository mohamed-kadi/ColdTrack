package com.coldtrack.modules.diagnosis.application;

import java.util.List;
import java.util.UUID;

public record DiagnosticRunPage(
        UUID shipmentId,
        int page,
        int size,
        boolean hasNext,
        List<DiagnosticRunView> diagnosticRuns) {

    public DiagnosticRunPage {
        diagnosticRuns = diagnosticRuns == null ? List.of() : List.copyOf(diagnosticRuns);
    }
}
