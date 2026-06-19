package com.coldtrack.modules.networktrust.application;

import com.coldtrack.modules.networktrust.domain.Participant;
import com.coldtrack.modules.networktrust.domain.ParticipantRole;
import java.util.UUID;

public record ParticipantView(
        UUID id,
        String name,
        ParticipantRole role,
        boolean active) {

    public static ParticipantView from(Participant participant) {
        return new ParticipantView(
                participant.id(),
                participant.name(),
                participant.role(),
                participant.active());
    }
}
