package com.coldtrack.modules.observationsinspections.application;

import com.coldtrack.shared.contracts.ObservationBatchSnapshot;
import java.util.Optional;
import java.util.UUID;

public interface ObservationImportQuery {

    Optional<ObservationImportView> readImport(
            UUID tenantId,
            UUID shipmentId,
            UUID batchId,
            int offset,
            int limit);

    Optional<ObservationBatchSnapshot> readBatchSnapshot(UUID tenantId, UUID batchId);
}
