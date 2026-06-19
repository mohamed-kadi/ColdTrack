package com.coldtrack.modules.diagnosis.domain;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

public record DiagnosticRunId(UUID value) {

    public DiagnosticRunId {
        if (value == null) {
            throw new IllegalArgumentException("Diagnostic run id is required");
        }
    }

    public static DiagnosticRunId deterministic(
            UUID tenantId,
            UUID evidencePackageId,
            DiagnosisPolicyVersion policyVersion,
            DiagnosticInputHash inputHash) {
        if (tenantId == null || evidencePackageId == null || policyVersion == null || inputHash == null) {
            throw new IllegalArgumentException("Diagnostic run deterministic identity inputs are required");
        }
        String key = tenantId + "|" + evidencePackageId + "|" + policyVersion.name() + "|" + inputHash.value();
        return new DiagnosticRunId(UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8)));
    }

    public static DiagnosticRunId of(UUID value) {
        return new DiagnosticRunId(value);
    }
}
