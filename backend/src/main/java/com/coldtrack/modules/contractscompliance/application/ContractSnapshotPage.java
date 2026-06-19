package com.coldtrack.modules.contractscompliance.application;

import java.util.List;
import java.util.UUID;

public record ContractSnapshotPage(
        UUID shipmentId,
        int page,
        int size,
        boolean hasNext,
        List<ContractSnapshotView> snapshots) {

    public ContractSnapshotPage {
        snapshots = snapshots == null ? List.of() : List.copyOf(snapshots);
    }
}
