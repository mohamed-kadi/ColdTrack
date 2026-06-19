package com.coldtrack.modules.diagnosis.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface VerdictRepository {

    boolean append(Verdict verdict);

    Optional<Verdict> readById(UUID tenantId, VerdictId verdictId);

    Optional<Verdict> readByDiagnosticRun(UUID tenantId, DiagnosticRunId diagnosticRunId);

    Optional<Verdict> readLatestByShipment(UUID tenantId, UUID shipmentId);

    List<Verdict> readByShipment(UUID tenantId, UUID shipmentId, int offset, int limit);
}
