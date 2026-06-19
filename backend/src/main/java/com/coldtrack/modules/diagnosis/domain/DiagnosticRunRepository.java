package com.coldtrack.modules.diagnosis.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DiagnosticRunRepository {

    void append(DiagnosticRun diagnosticRun);

    Optional<DiagnosticRun> readById(UUID tenantId, DiagnosticRunId runId);

    Optional<DiagnosticRun> readByEvidencePackageAndPolicyVersion(
            UUID tenantId,
            UUID evidencePackageId,
            DiagnosisPolicyVersion policyVersion);

    List<DiagnosticRun> readByShipment(UUID tenantId, UUID shipmentId, int offset, int limit);
}
