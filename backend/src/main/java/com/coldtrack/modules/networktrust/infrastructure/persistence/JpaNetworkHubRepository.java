package com.coldtrack.modules.networktrust.infrastructure.persistence;

import com.coldtrack.modules.networktrust.domain.NetworkHub;
import com.coldtrack.modules.networktrust.domain.NetworkHubRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

@Repository
public class JpaNetworkHubRepository implements NetworkHubRepository {

    private final SpringDataNetworkHubRepository repository;

    public JpaNetworkHubRepository(SpringDataNetworkHubRepository repository) {
        this.repository = repository;
    }

    @Override
    public Optional<NetworkHub> findByTenantId(UUID tenantId) {
        return repository.findByTenantId(tenantId)
                .map(entity -> new NetworkHub(entity.getId(), entity.getTenantId(), entity.getName()));
    }
}
