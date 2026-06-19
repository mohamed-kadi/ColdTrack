package com.coldtrack.modules.networktrust.application;

import com.coldtrack.modules.networktrust.domain.NetworkHub;
import com.coldtrack.modules.networktrust.domain.NetworkHubRepository;
import com.coldtrack.modules.networktrust.domain.Participant;
import com.coldtrack.modules.networktrust.domain.ParticipantOutbox;
import com.coldtrack.modules.networktrust.domain.ParticipantRepository;
import com.coldtrack.modules.networktrust.domain.ParticipantRole;
import com.coldtrack.shared.contracts.ParticipantQueryContract;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ParticipantService implements ParticipantQueryContract {

    private final NetworkHubRepository networkHubRepository;
    private final ParticipantRepository participantRepository;
    private final ParticipantOutbox participantOutbox;

    public ParticipantService(
            NetworkHubRepository networkHubRepository,
            ParticipantRepository participantRepository,
            ParticipantOutbox participantOutbox) {
        this.networkHubRepository = networkHubRepository;
        this.participantRepository = participantRepository;
        this.participantOutbox = participantOutbox;
    }

    @Transactional
    public ParticipantView onboard(UUID tenantId, UUID actorId, String name, ParticipantRole role) {
        NetworkHub hub = networkHubRepository.findByTenantId(tenantId)
                .orElseThrow(() -> new IllegalStateException("No network hub exists for tenant " + tenantId));
        Participant participant = Participant.onboard(hub.id(), tenantId, name, role, actorId, UUID.randomUUID());
        participantRepository.save(participant);
        participantOutbox.append(participant.pullDomainEvents());
        return ParticipantView.from(participant);
    }

    @Transactional(readOnly = true)
    public List<ParticipantView> list(UUID tenantId) {
        return participantRepository.findAll(tenantId).stream()
                .map(ParticipantView::from)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean existsActive(UUID tenantId, UUID participantId) {
        return participantRepository.existsActive(tenantId, participantId);
    }
}
