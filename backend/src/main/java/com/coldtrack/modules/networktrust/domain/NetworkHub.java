package com.coldtrack.modules.networktrust.domain;

import java.util.UUID;

public record NetworkHub(
        UUID id,
        UUID tenantId,
        String name) {
}
