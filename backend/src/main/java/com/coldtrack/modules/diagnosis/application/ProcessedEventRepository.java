package com.coldtrack.modules.diagnosis.application;

import java.time.Instant;
import java.util.UUID;

public interface ProcessedEventRepository {

    boolean claim(UUID tenantId, String consumerName, UUID eventId, Instant processedAt);

    boolean hasProcessed(String consumerName, UUID eventId);
}
