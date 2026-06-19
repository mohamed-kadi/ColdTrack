package com.coldtrack.modules.diagnosis.domain;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

public record VerdictId(UUID value) {

    public VerdictId {
        if (value == null) {
            throw new IllegalArgumentException("Verdict id is required");
        }
    }

    public static VerdictId forDiagnosticRun(DiagnosticRunId diagnosticRunId) {
        if (diagnosticRunId == null) {
            throw new IllegalArgumentException("Diagnostic run id is required");
        }
        return new VerdictId(UUID.nameUUIDFromBytes(
                ("Verdict|" + diagnosticRunId.value()).getBytes(StandardCharsets.UTF_8)));
    }

    public static VerdictId of(UUID value) {
        return new VerdictId(value);
    }
}
