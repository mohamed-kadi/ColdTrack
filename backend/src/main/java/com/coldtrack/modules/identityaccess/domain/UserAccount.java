package com.coldtrack.modules.identityaccess.domain;

import java.util.UUID;

public record UserAccount(
        UUID id,
        UUID tenantId,
        String email,
        String passwordHash,
        boolean active) {
}
