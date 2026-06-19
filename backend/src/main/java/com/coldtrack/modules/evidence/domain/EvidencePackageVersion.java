package com.coldtrack.modules.evidence.domain;

public record EvidencePackageVersion(int value) implements Comparable<EvidencePackageVersion> {

    public EvidencePackageVersion {
        if (value <= 0) {
            throw new IllegalArgumentException("Evidence package version must be positive");
        }
    }

    public static EvidencePackageVersion first() {
        return new EvidencePackageVersion(1);
    }

    public static EvidencePackageVersion of(int value) {
        return new EvidencePackageVersion(value);
    }

    public EvidencePackageVersion next() {
        return new EvidencePackageVersion(value + 1);
    }

    @Override
    public int compareTo(EvidencePackageVersion other) {
        return Integer.compare(value, other.value);
    }
}
