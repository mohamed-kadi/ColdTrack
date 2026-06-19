package com.coldtrack.modules.diagnosis.domain;

import java.util.UUID;

public record ResponsiblePartyReference(UUID value) {

    public ResponsiblePartyReference {
        if (value == null) {
            throw new IllegalArgumentException("Responsible party reference is required");
        }
    }

    public static ResponsiblePartyReference of(UUID value) {
        return new ResponsiblePartyReference(value);
    }
}
