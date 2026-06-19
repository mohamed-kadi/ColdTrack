package com.coldtrack.shared.contracts;

import java.time.Instant;
import java.util.UUID;

public record EvidenceManifestItemSnapshot(
        UUID manifestItemId,
        UUID packageId,
        int canonicalOrder,
        String canonicalKey,
        String sourceModule,
        String referenceType,
        String referenceId,
        String referenceVersion,
        String contentHash,
        Instant capturedAt) {}
