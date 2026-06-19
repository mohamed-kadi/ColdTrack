package com.coldtrack.shared.contracts;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface ObservationEvidenceQueryContract {

    Optional<ObservationEvidenceSnapshot> getObservationEvidence(
            UUID tenantId,
            UUID shipmentId,
            Instant fromInclusive,
            Instant toExclusive);
}
