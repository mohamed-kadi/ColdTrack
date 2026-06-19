package com.coldtrack.modules.evidence.domain;

import java.util.Locale;
import java.util.regex.Pattern;

public record EvidencePackageChecksum(String value) {

    private static final Pattern SHA_256 = Pattern.compile("^[0-9a-f]{64}$");

    public EvidencePackageChecksum {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Evidence package checksum is required");
        }
        value = value.trim().toLowerCase(Locale.ROOT);
        if (!SHA_256.matcher(value).matches()) {
            throw new IllegalArgumentException("Evidence package checksum must be a lowercase SHA-256 digest");
        }
    }

    public static EvidencePackageChecksum of(String value) {
        return new EvidencePackageChecksum(value);
    }
}
