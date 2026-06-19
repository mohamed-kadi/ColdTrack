package com.coldtrack.modules.contractscompliance.domain;

import java.util.UUID;

public record ResponsiblePartyRule(PartyType partyType, UUID participantId) {

    public ResponsiblePartyRule {
        if (partyType == null) {
            throw new IllegalArgumentException("Responsible party type is required");
        }
        if (partyType == PartyType.UNKNOWN && participantId != null) {
            throw new IllegalArgumentException("Unknown responsible party cannot reference a participant");
        }
    }

    public static ResponsiblePartyRule forPartyType(PartyType partyType) {
        return new ResponsiblePartyRule(partyType, null);
    }

    public static ResponsiblePartyRule forParticipant(PartyType partyType, UUID participantId) {
        if (participantId == null) {
            throw new IllegalArgumentException("Responsible participant id is required");
        }
        return new ResponsiblePartyRule(partyType, participantId);
    }

    public enum PartyType {
        SUPPLIER,
        CARRIER,
        WAREHOUSE,
        RETAILER_INTERNAL,
        EQUIPMENT,
        UNKNOWN
    }
}
