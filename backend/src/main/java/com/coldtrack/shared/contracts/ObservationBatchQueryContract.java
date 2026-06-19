package com.coldtrack.shared.contracts;

import java.util.Optional;
import java.util.UUID;

public interface ObservationBatchQueryContract {

    Optional<ObservationBatchSnapshot> getBatch(UUID tenantId, UUID batchId);
}
