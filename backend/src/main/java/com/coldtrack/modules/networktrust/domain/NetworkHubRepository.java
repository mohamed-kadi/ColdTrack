package com.coldtrack.modules.networktrust.domain;

import java.util.Optional;
import java.util.UUID;

public interface NetworkHubRepository {

    Optional<NetworkHub> findByTenantId(UUID tenantId);
}
