package com.coldtrack.modules.diagnosis.domain;

import java.util.Locale;
import java.util.regex.Pattern;

public record DiagnosticInputHash(String value) {

    private static final Pattern SHA_256 = Pattern.compile("^[0-9a-f]{64}$");

    public DiagnosticInputHash {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Diagnostic input hash is required");
        }
        value = value.trim().toLowerCase(Locale.ROOT);
        if (!SHA_256.matcher(value).matches()) {
            throw new IllegalArgumentException("Diagnostic input hash must be a lowercase SHA-256 digest");
        }
    }

    public static DiagnosticInputHash of(String value) {
        return new DiagnosticInputHash(value);
    }
}
