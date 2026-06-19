package com.coldtrack.shared.contracts;

import java.time.Instant;
import java.util.UUID;

public record CustodyWindowSnapshot(
        UUID custodyWindowId,
        UUID shipmentId,
        UUID participantId,
        String participantRole,
        String custodyType,
        Instant startedAt,
        Instant endedAt) {}
