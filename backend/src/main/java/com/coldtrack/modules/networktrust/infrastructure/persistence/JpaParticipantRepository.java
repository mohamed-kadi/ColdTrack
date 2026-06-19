package com.coldtrack.modules.networktrust.infrastructure.persistence;

import com.coldtrack.modules.networktrust.domain.Participant;
import com.coldtrack.modules.networktrust.domain.ParticipantRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Repository;

@Repository
public class JpaParticipantRepository implements ParticipantRepository {

    private final SpringDataParticipantRepository repository;

    public JpaParticipantRepository(SpringDataParticipantRepository repository) {
        this.repository = repository;
    }

    @Override
    public Participant save(Participant participant) {
        return repository.save(new ParticipantJpaEntity(participant)).toDomain();
    }

    @Override
    public boolean existsActive(UUID tenantId, UUID participantId) {
        return repository.existsByTenantIdAndIdAndActiveTrue(tenantId, participantId);
    }

    @Override
    public List<Participant> findAll(UUID tenantId) {
        return repository.findAllByTenantIdOrderByNameAsc(tenantId).stream()
                .map(ParticipantJpaEntity::toDomain)
                .toList();
    }
}
