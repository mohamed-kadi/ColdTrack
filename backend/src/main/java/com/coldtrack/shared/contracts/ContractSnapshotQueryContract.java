package com.coldtrack.shared.contracts;

import java.util.Optional;
import java.util.UUID;

public interface ContractSnapshotQueryContract {

    Optional<ContractSnapshotSnapshot> getContractSnapshot(UUID tenantId, UUID snapshotId);

    Optional<ContractSnapshotSnapshot> getLatestContractSnapshot(UUID tenantId, UUID shipmentId);
}
