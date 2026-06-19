package com.coldtrack.modules.diagnosis.domain;

public record DiagnosticRunVersion(int value) implements Comparable<DiagnosticRunVersion> {

    public DiagnosticRunVersion {
        if (value <= 0) {
            throw new IllegalArgumentException("Diagnostic run version must be positive");
        }
    }

    public static DiagnosticRunVersion first() {
        return new DiagnosticRunVersion(1);
    }

    public static DiagnosticRunVersion of(int value) {
        return new DiagnosticRunVersion(value);
    }

    public DiagnosticRunVersion next() {
        return new DiagnosticRunVersion(value + 1);
    }

    @Override
    public int compareTo(DiagnosticRunVersion other) {
        return Integer.compare(value, other.value);
    }
}
