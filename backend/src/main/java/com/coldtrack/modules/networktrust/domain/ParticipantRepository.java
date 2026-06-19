package com.coldtrack.modules.networktrust.domain;

import java.util.List;
import java.util.UUID;

public interface ParticipantRepository {

    Participant save(Participant participant);

    boolean existsActive(UUID tenantId, UUID participantId);

    List<Participant> findAll(UUID tenantId);
}
