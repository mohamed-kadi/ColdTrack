package com.coldtrack.modules.evidence.domain;

import com.coldtrack.modules.evidence.domain.events.EvidenceManifestCreated;
import com.coldtrack.shared.contracts.PolicyVersionSet;
import com.coldtrack.shared.events.DomainEvent;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

public final class EvidencePackage {

    private final EvidencePackageId id;
    private final UUID tenantId;
    private final UUID shipmentId;
    private final EvidencePackageVersion version;
    private final UUID contractSnapshotId;
    private final PolicyVersionSet policyVersionSet;
    private final EvidenceManifestPolicyVersion manifestPolicyVersion;
    private final EvidencePackageChecksum checksum;
    private final UUID actorId;
    private final UUID correlationId;
    private final Instant sealedAt;
    private final List<EvidenceManifestItem> manifestItems;
    private final List<DomainEvent> domainEvents = new ArrayList<>();

    private EvidencePackage(
            EvidencePackageId id,
            UUID tenantId,
            UUID shipmentId,
            EvidencePackageVersion version,
            UUID contractSnapshotId,
            PolicyVersionSet policyVersionSet,
            EvidencePackageChecksum checksum,
            UUID actorId,
            UUID correlationId,
            Instant sealedAt,
            List<EvidenceManifestItem> manifestItems,
            boolean emitCreatedEvent) {
        this.id = requireValue(id, "Evidence package id");
        this.tenantId = requireValue(tenantId, "Tenant id");
        this.shipmentId = requireValue(shipmentId, "Shipment id");
        this.version = requireValue(version, "Evidence package version");
        this.contractSnapshotId = requireValue(contractSnapshotId, "Contract snapshot id");
        this.policyVersionSet = requireValue(policyVersionSet, "Policy version set");
        this.manifestPolicyVersion = EvidenceManifestPolicyVersion.valueOf(policyVersionSet.evidenceManifestPolicyVersion());
        this.checksum = requireValue(checksum, "Evidence package checksum");
        this.actorId = requireValue(actorId, "Actor id");
        this.correlationId = requireValue(correlationId, "Correlation id");
        this.sealedAt = requireValue(sealedAt, "Sealed timestamp");
        this.manifestItems = new EvidenceManifestHasher().canonicalOrder(manifestItems);
        validateManifest();
        validateChecksum();
        if (emitCreatedEvent) {
            domainEvents.add(EvidenceManifestCreated.now(this));
        }
    }

    public static EvidencePackage seal(
            UUID tenantId,
            UUID shipmentId,
            EvidencePackageVersion version,
            UUID contractSnapshotId,
            PolicyVersionSet policyVersionSet,
            List<EvidenceManifestItem> manifestItems,
            UUID actorId,
            UUID correlationId,
            Instant sealedAt) {
        EvidencePackageChecksum checksum = new EvidenceManifestHasher().hash(manifestItems);
        return new EvidencePackage(
                EvidencePackageId.newId(),
                tenantId,
                shipmentId,
                version,
                contractSnapshotId,
                policyVersionSet,
                checksum,
                actorId,
                correlationId,
                sealedAt,
                manifestItems,
                true);
    }

    public static EvidencePackage rehydrate(
            EvidencePackageId id,
            UUID tenantId,
            UUID shipmentId,
            EvidencePackageVersion version,
            UUID contractSnapshotId,
            PolicyVersionSet policyVersionSet,
            EvidencePackageChecksum checksum,
            UUID actorId,
            UUID correlationId,
            Instant sealedAt,
            List<EvidenceManifestItem> manifestItems) {
        return new EvidencePackage(
                id,
                tenantId,
                shipmentId,
                version,
                contractSnapshotId,
                policyVersionSet,
                checksum,
                actorId,
                correlationId,
                sealedAt,
                manifestItems,
                false);
    }

    public List<DomainEvent> pullDomainEvents() {
        List<DomainEvent> events = List.copyOf(domainEvents);
        domainEvents.clear();
        return events;
    }

    public EvidencePackageId id() {
        return id;
    }

    public UUID tenantId() {
        return tenantId;
    }

    public UUID shipmentId() {
        return shipmentId;
    }

    public EvidencePackageVersion version() {
        return version;
    }

    public UUID contractSnapshotId() {
        return contractSnapshotId;
    }

    public PolicyVersionSet policyVersionSet() {
        return policyVersionSet;
    }

    public EvidenceManifestPolicyVersion manifestPolicyVersion() {
        return manifestPolicyVersion;
    }

    public EvidencePackageChecksum checksum() {
        return checksum;
    }

    public UUID actorId() {
        return actorId;
    }

    public UUID correlationId() {
        return correlationId;
    }

    public Instant sealedAt() {
        return sealedAt;
    }

    public List<EvidenceManifestItem> manifestItems() {
        return List.copyOf(manifestItems);
    }

    private void validateManifest() {
        if (manifestItems.isEmpty()) {
            throw new IllegalArgumentException("Evidence package requires at least one manifest item");
        }
        Set<String> canonicalKeys = new HashSet<>();
        for (EvidenceManifestItem item : manifestItems) {
            if (!canonicalKeys.add(item.canonicalKey())) {
                throw new IllegalArgumentException("Evidence manifest item references must be unique");
            }
        }
    }

    private void validateChecksum() {
        EvidencePackageChecksum calculated = new EvidenceManifestHasher().hash(manifestItems);
        if (!checksum.equals(calculated)) {
            throw new IllegalArgumentException("Evidence package checksum does not match manifest items");
        }
    }

    private static <T> T requireValue(T value, String field) {
        return Objects.requireNonNull(value, field + " is required");
    }
}
