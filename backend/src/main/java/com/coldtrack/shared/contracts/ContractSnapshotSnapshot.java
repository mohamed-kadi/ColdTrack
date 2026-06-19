package com.coldtrack.shared.contracts;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ContractSnapshotSnapshot(
        UUID snapshotId,
        UUID tenantId,
        UUID shipmentId,
        int version,
        UUID supersededSnapshotId,
        UUID actorId,
        Instant capturedAt,
        List<ContractSnapshotTermSnapshot> terms) {

    public ContractSnapshotSnapshot {
        terms = List.copyOf(terms);
    }
}
