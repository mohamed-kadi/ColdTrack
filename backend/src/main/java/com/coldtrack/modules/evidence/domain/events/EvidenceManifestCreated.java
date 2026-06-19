package com.coldtrack.modules.evidence.domain.events;

import com.coldtrack.modules.evidence.domain.EvidencePackage;
import com.coldtrack.shared.contracts.PolicyVersionSet;
import com.coldtrack.shared.events.DomainEvent;
import java.time.Instant;
import java.util.UUID;

public record EvidenceManifestCreated(
        UUID eventId,
        String eventType,
        int eventVersion,
        UUID tenantId,
        UUID actorId,
        UUID aggregateId,
        UUID correlationId,
        UUID causationId,
        Instant occurredAt,
        Instant recordedAt,
        UUID packageId,
        UUID shipmentId,
        int packageVersion,
        String manifestChecksum,
        int itemCount,
        PolicyVersionSet policyVersionSet) implements DomainEvent {

    public static EvidenceManifestCreated now(EvidencePackage evidencePackage) {
        EvidencePackage requiredPackage = requireValue(evidencePackage, "Evidence package");
        return new EvidenceManifestCreated(
                UUID.randomUUID(),
                "EvidenceManifestCreated",
                1,
                requiredPackage.tenantId(),
                requiredPackage.actorId(),
                requiredPackage.id().value(),
                requiredPackage.correlationId(),
                null,
                requiredPackage.sealedAt(),
                Instant.now(),
                requiredPackage.id().value(),
                requiredPackage.shipmentId(),
                requiredPackage.version().value(),
                requiredPackage.checksum().value(),
                requiredPackage.manifestItems().size(),
                requiredPackage.policyVersionSet());
    }

    private static <T> T requireValue(T value, String field) {
        if (value == null) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value;
    }
}
