package com.coldtrack.platform.auth;

import java.util.UUID;

public record AuthenticatedUser(
        UUID userId,
        UUID tenantId,
        String email) {
}
