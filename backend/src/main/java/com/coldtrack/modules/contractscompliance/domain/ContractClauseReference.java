package com.coldtrack.modules.contractscompliance.domain;

public record ContractClauseReference(String value) {

    public ContractClauseReference {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Contract clause reference must not be blank");
        }
        value = value.trim();
    }

    public static ContractClauseReference of(String value) {
        return new ContractClauseReference(value);
    }
}
