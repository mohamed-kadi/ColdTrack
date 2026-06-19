package com.coldtrack.modules.networktrust.infrastructure.persistence;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface SpringDataParticipantRepository extends JpaRepository<ParticipantJpaEntity, UUID> {

    boolean existsByTenantIdAndIdAndActiveTrue(UUID tenantId, UUID id);

    List<ParticipantJpaEntity> findAllByTenantIdOrderByNameAsc(UUID tenantId);
}
