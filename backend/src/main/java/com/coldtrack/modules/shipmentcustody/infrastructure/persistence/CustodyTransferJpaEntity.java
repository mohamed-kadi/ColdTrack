package com.coldtrack.modules.shipmentcustody.infrastructure.persistence;

import com.coldtrack.modules.shipmentcustody.domain.CustodyTransfer;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "shipmentcustody_custody_transfers")
class CustodyTransferJpaEntity {

    @Id
    @Column(name = "transfer_id")
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shipment_id", nullable = false)
    private ShipmentJpaEntity shipment;

    @Column(name = "party_participant_id", nullable = false)
    private UUID participantId;

    @Column(name = "window_start_time", nullable = false)
    private Instant startedAt;

    @Column(name = "window_end_time")
    private Instant endedAt;

    protected CustodyTransferJpaEntity() {
    }

    CustodyTransferJpaEntity(UUID tenantId, ShipmentJpaEntity shipment, CustodyTransfer custodyTransfer) {
        this.id = custodyTransfer.id();
        this.tenantId = tenantId;
        this.shipment = shipment;
        update(custodyTransfer);
    }

    void update(CustodyTransfer custodyTransfer) {
        this.participantId = custodyTransfer.participantId();
        this.startedAt = custodyTransfer.startedAt();
        this.endedAt = custodyTransfer.endedAt();
    }

    UUID getId() {
        return id;
    }

    CustodyTransfer toDomain() {
        return new CustodyTransfer(id, participantId, startedAt, endedAt);
    }
}
