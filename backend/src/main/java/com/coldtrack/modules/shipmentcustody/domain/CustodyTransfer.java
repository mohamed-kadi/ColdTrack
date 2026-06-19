package com.coldtrack.modules.shipmentcustody.domain;

import java.time.Instant;
import java.util.UUID;

public record CustodyTransfer(
        UUID id,
        UUID participantId,
        Instant startedAt,
        Instant endedAt) {

    public CustodyTransfer {
        if (id == null || participantId == null || startedAt == null) {
            throw new IllegalArgumentException("Custody transfer id, participant, and start time are required");
        }
        if (endedAt != null && endedAt.isBefore(startedAt)) {
            throw new IllegalArgumentException("Custody window cannot end before it starts");
        }
    }

    public static CustodyTransfer open(UUID participantId, Instant startedAt) {
        return new CustodyTransfer(UUID.randomUUID(), participantId, startedAt, null);
    }

    public CustodyTransfer close(Instant endedAt) {
        if (this.endedAt != null) {
            throw new IllegalStateException("Custody window is already closed");
        }
        return new CustodyTransfer(id, participantId, startedAt, endedAt);
    }

    public boolean active() {
        return endedAt == null;
    }
}
