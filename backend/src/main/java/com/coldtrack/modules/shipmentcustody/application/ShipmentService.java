package com.coldtrack.modules.shipmentcustody.application;

import com.coldtrack.modules.shipmentcustody.domain.CustodyTransfer;
import com.coldtrack.modules.shipmentcustody.domain.Shipment;
import com.coldtrack.modules.shipmentcustody.domain.ShipmentOutbox;
import com.coldtrack.modules.shipmentcustody.domain.ShipmentRepository;
import com.coldtrack.shared.contracts.ParticipantQueryContract;
import com.coldtrack.shared.contracts.CustodyWindowSnapshot;
import com.coldtrack.shared.contracts.ShipmentEvidenceQueryContract;
import com.coldtrack.shared.contracts.ShipmentEvidenceSnapshot;
import com.coldtrack.shared.contracts.ShipmentQueryContract;
import com.coldtrack.shared.events.DomainEvent;
import java.time.Instant;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ShipmentService implements ShipmentQueryContract, ShipmentEvidenceQueryContract {

    private final ShipmentRepository shipmentRepository;
    private final ShipmentOutbox shipmentOutbox;
    private final ParticipantQueryContract participantQueryContract;

    public ShipmentService(
            ShipmentRepository shipmentRepository,
            ShipmentOutbox shipmentOutbox,
            ParticipantQueryContract participantQueryContract) {
        this.shipmentRepository = shipmentRepository;
        this.shipmentOutbox = shipmentOutbox;
        this.participantQueryContract = participantQueryContract;
    }

    @Transactional
    public ShipmentView create(
            UUID tenantId,
            UUID actorId,
            String trackingReference,
            String origin,
            String destination,
            UUID startingParticipantId,
            Instant custodyStartedAt) {
        requireActiveParticipant(tenantId, startingParticipantId);
        Shipment shipment = Shipment.create(
                tenantId,
                trackingReference,
                origin,
                destination,
                startingParticipantId,
                actorId,
                effectiveTime(custodyStartedAt));
        return persist(shipment);
    }

    @Transactional
    public ShipmentView transferCustody(
            UUID tenantId,
            UUID actorId,
            UUID shipmentId,
            UUID toParticipantId,
            Instant transferredAt) {
        requireActiveParticipant(tenantId, toParticipantId);
        Shipment shipment = findShipment(tenantId, shipmentId);
        shipment.transferCustody(toParticipantId, actorId, effectiveTime(transferredAt));
        return persist(shipment);
    }

    @Transactional
    public ShipmentView complete(UUID tenantId, UUID actorId, UUID shipmentId, Instant completedAt) {
        Shipment shipment = findShipment(tenantId, shipmentId);
        shipment.complete(actorId, effectiveTime(completedAt));
        return persist(shipment);
    }

    @Transactional(readOnly = true)
    public List<ShipmentView> list(UUID tenantId) {
        return shipmentRepository.findAll(tenantId).stream()
                .map(ShipmentView::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public ShipmentView get(UUID tenantId, UUID shipmentId) {
        return ShipmentView.from(findShipment(tenantId, shipmentId));
    }

    @Override
    @Transactional(readOnly = true)
    public boolean exists(UUID tenantId, UUID shipmentId) {
        return tenantId != null && shipmentId != null && shipmentRepository.exists(tenantId, shipmentId);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ShipmentEvidenceSnapshot> getShipmentEvidence(UUID tenantId, UUID shipmentId) {
        if (tenantId == null || shipmentId == null) {
            return Optional.empty();
        }
        return shipmentRepository.findById(tenantId, shipmentId)
                .map(this::toEvidenceSnapshot);
    }

    private ShipmentView persist(Shipment shipment) {
        List<DomainEvent> events = shipment.pullDomainEvents();
        Shipment savedShipment = shipmentRepository.save(shipment);
        shipmentOutbox.append(events);
        return ShipmentView.from(savedShipment);
    }

    private Shipment findShipment(UUID tenantId, UUID shipmentId) {
        return shipmentRepository.findById(tenantId, shipmentId)
                .orElseThrow(() -> new NoSuchElementException("Shipment not found"));
    }

    private void requireActiveParticipant(UUID tenantId, UUID participantId) {
        if (participantId == null || !participantQueryContract.existsActive(tenantId, participantId)) {
            throw new IllegalArgumentException("Participant must exist and be active");
        }
    }

    private Instant effectiveTime(Instant time) {
        return time == null ? Instant.now() : time;
    }

    private ShipmentEvidenceSnapshot toEvidenceSnapshot(Shipment shipment) {
        List<CustodyTransfer> custodyTimeline = shipment.custodyTimeline();
        Instant firstCustodyStart = custodyTimeline.stream()
                .map(CustodyTransfer::startedAt)
                .min(Instant::compareTo)
                .orElse(null);
        Instant finalCustodyEnd = custodyTimeline.stream()
                .map(CustodyTransfer::endedAt)
                .filter(endedAt -> endedAt != null)
                .max(Instant::compareTo)
                .orElse(null);
        return new ShipmentEvidenceSnapshot(
                shipment.id(),
                shipment.tenantId(),
                shipment.trackingReference(),
                shipment.status().name(),
                firstCustodyStart,
                null,
                null,
                firstCustodyStart,
                finalCustodyEnd,
                custodyTimeline.stream()
                        .map(transfer -> new CustodyWindowSnapshot(
                                transfer.id(),
                                shipment.id(),
                                transfer.participantId(),
                                null,
                                "CUSTODY",
                                transfer.startedAt(),
                                transfer.endedAt()))
                        .toList());
    }
}
