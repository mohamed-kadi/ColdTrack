package com.coldtrack.modules.contractscompliance.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ContractSnapshotRepository {

    void append(ContractSnapshot snapshot);

    Optional<ContractSnapshot> readById(UUID tenantId, ContractSnapshotId snapshotId);

    Optional<ContractSnapshot> readLatestForShipment(UUID tenantId, UUID shipmentId);

    List<ContractSnapshot> readByShipment(UUID tenantId, UUID shipmentId, int page, int size);
}
