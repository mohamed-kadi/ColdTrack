package com.coldtrack.modules.evidence.domain;

import java.util.Locale;
import java.util.regex.Pattern;

public record EvidenceContentHash(String value) {

    private static final Pattern SHA_256 = Pattern.compile("^[0-9a-f]{64}$");

    public EvidenceContentHash {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Evidence content hash is required");
        }
        value = value.trim().toLowerCase(Locale.ROOT);
        if (!SHA_256.matcher(value).matches()) {
            throw new IllegalArgumentException("Evidence content hash must be a lowercase SHA-256 digest");
        }
    }

    public static EvidenceContentHash of(String value) {
        return new EvidenceContentHash(value);
    }
}
