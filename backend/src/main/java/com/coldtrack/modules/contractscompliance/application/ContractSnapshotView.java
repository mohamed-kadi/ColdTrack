package com.coldtrack.modules.contractscompliance.application;

import com.coldtrack.modules.contractscompliance.domain.ContractSnapshot;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ContractSnapshotView(
        UUID snapshotId,
        UUID shipmentId,
        int version,
        UUID supersededSnapshotId,
        UUID actorId,
        Instant capturedAt,
        List<ContractSnapshotTermView> terms) {

    public ContractSnapshotView {
        terms = terms == null ? List.of() : List.copyOf(terms);
    }

    public static ContractSnapshotView from(ContractSnapshot snapshot) {
        return new ContractSnapshotView(
                snapshot.id().value(),
                snapshot.shipmentId(),
                snapshot.version().value(),
                snapshot.supersededSnapshotId() == null ? null : snapshot.supersededSnapshotId().value(),
                snapshot.actorId(),
                snapshot.capturedAt(),
                snapshot.terms().stream().map(ContractSnapshotTermView::from).toList());
    }
}
