package com.coldtrack.modules.networktrust.infrastructure.persistence;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface SpringDataNetworkHubRepository extends JpaRepository<NetworkHubJpaEntity, UUID> {

    Optional<NetworkHubJpaEntity> findByTenantId(UUID tenantId);
}
