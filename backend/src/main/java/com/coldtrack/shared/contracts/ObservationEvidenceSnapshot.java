package com.coldtrack.shared.contracts;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ObservationEvidenceSnapshot(
        UUID tenantId,
        UUID shipmentId,
        Instant capturedAt,
        List<UUID> importBatchIds,
        List<ObservationEvidenceItem> observations) {

    public ObservationEvidenceSnapshot {
        importBatchIds = List.copyOf(importBatchIds);
        observations = List.copyOf(observations);
    }
}
