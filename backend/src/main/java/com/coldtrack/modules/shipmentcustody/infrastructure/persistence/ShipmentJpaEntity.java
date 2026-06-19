package com.coldtrack.modules.shipmentcustody.infrastructure.persistence;

import com.coldtrack.modules.shipmentcustody.domain.CustodyTransfer;
import com.coldtrack.modules.shipmentcustody.domain.Shipment;
import com.coldtrack.modules.shipmentcustody.domain.ShipmentStatus;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Entity
@Table(name = "shipmentcustody_shipments")
class ShipmentJpaEntity {

    @Id
    @Column(name = "shipment_id")
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "tracking_reference", nullable = false)
    private String trackingReference;

    @Column(name = "origin", nullable = false)
    private String origin;

    @Column(name = "destination", nullable = false)
    private String destination;

    @Column(name = "status", nullable = false)
    private String status;

    @Column(name = "correlation_id", nullable = false)
    private UUID correlationId;

    @Column(name = "last_event_id", nullable = false)
    private UUID lastEventId;

    @Version
    @Column(name = "version", nullable = false)
    private int version;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(mappedBy = "shipment", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @OrderBy("startedAt ASC")
    private List<CustodyTransferJpaEntity> custodyTransfers = new ArrayList<>();

    protected ShipmentJpaEntity() {
    }

    ShipmentJpaEntity(Shipment shipment) {
        this.id = shipment.id();
        this.createdAt = Instant.now();
        updateExisting(shipment);
        addMissingCustodyTransfers(shipment.custodyTimeline());
    }

    void updateExisting(Shipment shipment) {
        this.tenantId = shipment.tenantId();
        this.trackingReference = shipment.trackingReference();
        this.origin = shipment.origin();
        this.destination = shipment.destination();
        this.status = shipment.status().name();
        this.correlationId = shipment.correlationId();
        this.lastEventId = shipment.lastEventId();
        this.updatedAt = Instant.now();
        updateExistingCustodyTransfers(shipment.custodyTimeline());
    }

    void addMissingCustodyTransfers(List<CustodyTransfer> timeline) {
        Set<UUID> existingIds = custodyTransfers.stream()
                .map(CustodyTransferJpaEntity::getId)
                .collect(Collectors.toSet());
        timeline.stream()
                .filter(transfer -> !existingIds.contains(transfer.id()))
                .forEach(transfer -> custodyTransfers.add(new CustodyTransferJpaEntity(tenantId, this, transfer)));
    }

    Shipment toDomain() {
        return Shipment.rehydrate(
                id,
                tenantId,
                trackingReference,
                origin,
                destination,
                ShipmentStatus.valueOf(status),
                custodyTransfers.stream().map(CustodyTransferJpaEntity::toDomain).toList(),
                correlationId,
                lastEventId,
                version);
    }

    private void updateExistingCustodyTransfers(List<CustodyTransfer> timeline) {
        Set<UUID> currentIds = timeline.stream().map(CustodyTransfer::id).collect(Collectors.toSet());
        custodyTransfers.removeIf(entity -> !currentIds.contains(entity.getId()));
        Map<UUID, CustodyTransferJpaEntity> existing = new HashMap<>();
        custodyTransfers.forEach(entity -> existing.put(entity.getId(), entity));

        for (CustodyTransfer transfer : timeline) {
            CustodyTransferJpaEntity entity = existing.get(transfer.id());
            if (entity != null) {
                entity.update(transfer);
            }
        }
    }
}
