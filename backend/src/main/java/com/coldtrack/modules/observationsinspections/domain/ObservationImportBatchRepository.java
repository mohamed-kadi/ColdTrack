package com.coldtrack.modules.observationsinspections.domain;

import java.util.Optional;
import java.util.UUID;

public interface ObservationImportBatchRepository {

    void append(ObservationImportBatch batch);

    void appendRow(ObservationImportRow row);

    Optional<ObservationImportBatch> readById(UUID tenantId, UUID batchId);
}
