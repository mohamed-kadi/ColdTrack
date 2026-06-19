package com.coldtrack.shared.contracts;

import java.util.List;
import java.util.UUID;

public record ParticipantSnapshot(
        UUID participantId,
        UUID tenantId,
        String displayName,
        String status,
        List<String> roles) {

    public ParticipantSnapshot {
        roles = List.copyOf(roles);
    }
}
