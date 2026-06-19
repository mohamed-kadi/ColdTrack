package com.coldtrack.modules.dataqualitytrust.application;

import java.time.Instant;
import java.util.UUID;

public interface ProcessedEventRepository {

    boolean claim(UUID tenantId, String consumerName, UUID eventId, Instant processedAt);
}
