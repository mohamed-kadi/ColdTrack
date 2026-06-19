package com.coldtrack.modules.identityaccess.application;

import java.util.UUID;

public record LoginResult(
        String token,
        UUID userId,
        UUID tenantId,
        String email) {
}
