package com.coldtrack.modules.contractscompliance.domain;

import java.util.UUID;

public record ContractTermId(UUID value) {

    public ContractTermId {
        if (value == null) {
            throw new IllegalArgumentException("Contract term id is required");
        }
    }

    public static ContractTermId newId() {
        return new ContractTermId(UUID.randomUUID());
    }

    public static ContractTermId of(UUID value) {
        return new ContractTermId(value);
    }
}
