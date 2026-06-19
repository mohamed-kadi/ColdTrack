package com.coldtrack.modules.contractscompliance.domain.events;

import com.coldtrack.modules.contractscompliance.domain.ContractSnapshot;
import com.coldtrack.modules.contractscompliance.domain.ContractSnapshotId;
import com.coldtrack.modules.contractscompliance.domain.ContractSnapshotTerm;
import com.coldtrack.shared.events.DomainEvent;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ContractSnapshotCreated(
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
        UUID snapshotId,
        UUID shipmentId,
        int snapshotVersion,
        UUID supersededSnapshotId,
        int termCount,
        List<TermSummary> termSummary) implements DomainEvent {

    public ContractSnapshotCreated {
        termSummary = List.copyOf(termSummary);
    }

    public static ContractSnapshotCreated now(ContractSnapshot snapshot) {
        ContractSnapshot requiredSnapshot = requireValue(snapshot, "Contract snapshot");
        return new ContractSnapshotCreated(
                UUID.randomUUID(),
                "ContractSnapshotCreated",
                1,
                requiredSnapshot.tenantId(),
                requiredSnapshot.actorId(),
                requiredSnapshot.id().value(),
                requiredSnapshot.correlationId(),
                null,
                requiredSnapshot.capturedAt(),
                Instant.now(),
                requiredSnapshot.id().value(),
                requiredSnapshot.shipmentId(),
                requiredSnapshot.version().value(),
                value(requiredSnapshot.supersededSnapshotId()),
                requiredSnapshot.terms().size(),
                requiredSnapshot.terms().stream().map(TermSummary::from).toList());
    }

    private static UUID value(ContractSnapshotId snapshotId) {
        return snapshotId == null ? null : snapshotId.value();
    }

    private static <T> T requireValue(T value, String field) {
        if (value == null) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value;
    }

    public record TermSummary(
            UUID termId,
            String termType,
            String sourceLabel,
            String clauseReference) {

        private static TermSummary from(ContractSnapshotTerm term) {
            return new TermSummary(
                    term.id().value(),
                    term.type().name(),
                    term.sourceLabel(),
                    term.clauseReference() == null ? null : term.clauseReference().value());
        }
    }
}
