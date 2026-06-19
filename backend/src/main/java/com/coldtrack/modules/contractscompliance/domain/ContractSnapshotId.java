package com.coldtrack.modules.contractscompliance.domain;

import java.util.UUID;

public record ContractSnapshotId(UUID value) {

    public ContractSnapshotId {
        if (value == null) {
            throw new IllegalArgumentException("Contract snapshot id is required");
        }
    }

    public static ContractSnapshotId newId() {
        return new ContractSnapshotId(UUID.randomUUID());
    }

    public static ContractSnapshotId of(UUID value) {
        return new ContractSnapshotId(value);
    }
}
