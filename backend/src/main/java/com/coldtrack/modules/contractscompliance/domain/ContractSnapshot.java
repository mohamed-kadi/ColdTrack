package com.coldtrack.modules.contractscompliance.domain;

import com.coldtrack.modules.contractscompliance.domain.events.ContractSnapshotCreated;
import com.coldtrack.shared.events.DomainEvent;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

public final class ContractSnapshot {

    private final ContractSnapshotId id;
    private final UUID tenantId;
    private final UUID shipmentId;
    private final ContractSnapshotVersion version;
    private final ContractSnapshotId supersededSnapshotId;
    private final UUID actorId;
    private final UUID correlationId;
    private final Instant capturedAt;
    private final List<ContractSnapshotTerm> terms;
    private final List<DomainEvent> domainEvents = new ArrayList<>();

    private ContractSnapshot(
            ContractSnapshotId id,
            UUID tenantId,
            UUID shipmentId,
            ContractSnapshotVersion version,
            ContractSnapshotId supersededSnapshotId,
            UUID actorId,
            UUID correlationId,
            Instant capturedAt,
            List<ContractSnapshotTerm> terms,
            boolean emitCreatedEvent) {
        this.id = requireValue(id, "Contract snapshot id");
        this.tenantId = requireValue(tenantId, "Tenant id");
        this.shipmentId = requireValue(shipmentId, "Shipment id");
        this.version = requireValue(version, "Contract snapshot version");
        this.supersededSnapshotId = supersededSnapshotId;
        this.actorId = requireValue(actorId, "Actor id");
        this.correlationId = requireValue(correlationId, "Correlation id");
        this.capturedAt = requireValue(capturedAt, "Captured timestamp");
        this.terms = List.copyOf(terms == null ? List.of() : terms);
        validateVersionShape();
        validateTerms();
        if (emitCreatedEvent) {
            domainEvents.add(ContractSnapshotCreated.now(this));
        }
    }

    public static ContractSnapshot captureFirst(
            UUID tenantId,
            UUID shipmentId,
            List<ContractSnapshotTerm> terms,
            UUID actorId,
            UUID correlationId,
            Instant capturedAt) {
        return new ContractSnapshot(
                ContractSnapshotId.newId(),
                tenantId,
                shipmentId,
                ContractSnapshotVersion.first(),
                null,
                actorId,
                correlationId,
                capturedAt,
                terms,
                true);
    }

    public static ContractSnapshot supersede(
            ContractSnapshot previousSnapshot,
            List<ContractSnapshotTerm> terms,
            UUID actorId,
            UUID correlationId,
            Instant capturedAt) {
        requireValue(previousSnapshot, "Previous contract snapshot");
        return new ContractSnapshot(
                ContractSnapshotId.newId(),
                previousSnapshot.tenantId(),
                previousSnapshot.shipmentId(),
                previousSnapshot.version().next(),
                previousSnapshot.id(),
                actorId,
                correlationId,
                capturedAt,
                terms,
                true);
    }

    public static ContractSnapshot rehydrate(
            ContractSnapshotId id,
            UUID tenantId,
            UUID shipmentId,
            ContractSnapshotVersion version,
            ContractSnapshotId supersededSnapshotId,
            UUID actorId,
            UUID correlationId,
            Instant capturedAt,
            List<ContractSnapshotTerm> terms) {
        return new ContractSnapshot(
                id,
                tenantId,
                shipmentId,
                version,
                supersededSnapshotId,
                actorId,
                correlationId,
                capturedAt,
                terms,
                false);
    }

    public List<DomainEvent> pullDomainEvents() {
        List<DomainEvent> events = List.copyOf(domainEvents);
        domainEvents.clear();
        return events;
    }

    public ContractSnapshotId id() {
        return id;
    }

    public UUID tenantId() {
        return tenantId;
    }

    public UUID shipmentId() {
        return shipmentId;
    }

    public ContractSnapshotVersion version() {
        return version;
    }

    public ContractSnapshotId supersededSnapshotId() {
        return supersededSnapshotId;
    }

    public UUID actorId() {
        return actorId;
    }

    public UUID correlationId() {
        return correlationId;
    }

    public Instant capturedAt() {
        return capturedAt;
    }

    public List<ContractSnapshotTerm> terms() {
        return terms.stream()
                .sorted(Comparator.comparing(term -> term.id().value()))
                .toList();
    }

    private void validateVersionShape() {
        if (version.value() == 1 && supersededSnapshotId != null) {
            throw new IllegalArgumentException("First contract snapshot version cannot supersede another snapshot");
        }
        if (version.value() > 1 && supersededSnapshotId == null) {
            throw new IllegalArgumentException("Superseding contract snapshots require a previous snapshot reference");
        }
    }

    private void validateTerms() {
        if (terms.isEmpty()) {
            throw new IllegalArgumentException("Contract snapshot requires at least one diagnostic term");
        }
        Set<ContractTermId> seenTermIds = new HashSet<>();
        for (ContractSnapshotTerm term : terms) {
            requireValue(term, "Contract snapshot term");
            if (!seenTermIds.add(term.id())) {
                throw new IllegalArgumentException("Contract snapshot term ids must be unique");
            }
        }
    }

    private static <T> T requireValue(T value, String field) {
        return Objects.requireNonNull(value, field + " is required");
    }
}
