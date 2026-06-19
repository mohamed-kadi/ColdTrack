package com.coldtrack.shared.contracts;

import java.util.Optional;
import java.util.UUID;

public interface ParticipantQueryContract {

    boolean existsActive(UUID tenantId, UUID participantId);

    default Optional<ParticipantSnapshot> findParticipant(UUID tenantId, UUID participantId) {
        return Optional.empty();
    }

    default boolean hasRole(UUID tenantId, UUID participantId, String role) {
        return findParticipant(tenantId, participantId)
                .map(participant -> participant.roles().contains(role))
                .orElse(false);
    }
}
