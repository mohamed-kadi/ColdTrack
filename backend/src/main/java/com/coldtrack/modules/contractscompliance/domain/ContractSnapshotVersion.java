package com.coldtrack.modules.contractscompliance.domain;

public record ContractSnapshotVersion(int value) implements Comparable<ContractSnapshotVersion> {

    public ContractSnapshotVersion {
        if (value <= 0) {
            throw new IllegalArgumentException("Contract snapshot version must be positive");
        }
    }

    public static ContractSnapshotVersion first() {
        return new ContractSnapshotVersion(1);
    }

    public static ContractSnapshotVersion of(int value) {
        return new ContractSnapshotVersion(value);
    }

    public ContractSnapshotVersion next() {
        return new ContractSnapshotVersion(value + 1);
    }

    @Override
    public int compareTo(ContractSnapshotVersion other) {
        return Integer.compare(value, other.value);
    }
}
