package com.coldtrack.modules.evidence.domain;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;

public final class EvidenceManifestHasher {

    private static final String CANONICAL_FORMAT_VERSION = "EVIDENCE_MANIFEST_CANONICAL_V1";

    public EvidencePackageChecksum hash(List<EvidenceManifestItem> manifestItems) {
        List<EvidenceManifestItem> orderedItems = canonicalOrder(manifestItems);
        if (orderedItems.isEmpty()) {
            throw new IllegalArgumentException("Evidence manifest requires at least one item");
        }
        return EvidencePackageChecksum.of(sha256(canonicalRepresentation(orderedItems)));
    }

    public List<EvidenceManifestItem> canonicalOrder(List<EvidenceManifestItem> manifestItems) {
        return List.copyOf(manifestItems == null ? List.of() : manifestItems).stream()
                .map(item -> Objects.requireNonNull(item, "Evidence manifest item is required"))
                .sorted(Comparator.comparing(EvidenceManifestItem::canonicalKey)
                        .thenComparing(item -> item.contentHash().value())
                        .thenComparing(item -> item.capturedAt().toString()))
                .toList();
    }

    public String canonicalRepresentation(List<EvidenceManifestItem> manifestItems) {
        StringBuilder builder = new StringBuilder();
        appendField(builder, CANONICAL_FORMAT_VERSION);
        for (EvidenceManifestItem item : canonicalOrder(manifestItems)) {
            appendField(builder, item.sourceModule().value());
            appendField(builder, item.referenceType().name());
            appendField(builder, item.referenceId().value());
            appendField(builder, item.referenceVersion() == null ? "" : item.referenceVersion().value());
            appendField(builder, item.contentHash().value());
            appendField(builder, item.capturedAt().toString());
        }
        return builder.toString();
    }

    private void appendField(StringBuilder builder, String value) {
        builder.append(value.length()).append(':').append(value).append(';');
    }

    private String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }
}
