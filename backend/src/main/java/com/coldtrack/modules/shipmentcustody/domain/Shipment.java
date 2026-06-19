package com.coldtrack.modules.shipmentcustody.domain;

import com.coldtrack.modules.shipmentcustody.domain.events.CustodyTransferred;
import com.coldtrack.modules.shipmentcustody.domain.events.ShipmentCompleted;
import com.coldtrack.modules.shipmentcustody.domain.events.ShipmentCreated;
import com.coldtrack.shared.events.DomainEvent;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

public class Shipment {

    private final UUID id;
    private final UUID tenantId;
    private final String trackingReference;
    private final String origin;
    private final String destination;
    private final List<CustodyTransfer> custodyTimeline;
    private final UUID correlationId;
    private ShipmentStatus status;
    private UUID lastEventId;
    private final int version;
    private final List<DomainEvent> domainEvents = new ArrayList<>();

    private Shipment(
            UUID id,
            UUID tenantId,
            String trackingReference,
            String origin,
            String destination,
            ShipmentStatus status,
            List<CustodyTransfer> custodyTimeline,
            UUID correlationId,
            UUID lastEventId,
            int version) {
        this.id = requireValue(id, "Shipment id");
        this.tenantId = requireValue(tenantId, "Tenant id");
        this.trackingReference = requireText(trackingReference, "Tracking reference");
        this.origin = requireText(origin, "Origin");
        this.destination = requireText(destination, "Destination");
        this.status = requireValue(status, "Shipment status");
        this.custodyTimeline = new ArrayList<>(custodyTimeline);
        this.correlationId = requireValue(correlationId, "Correlation id");
        this.lastEventId = requireValue(lastEventId, "Last event id");
        this.version = version;
        validateTimeline();
    }

    public static Shipment create(
            UUID tenantId,
            String trackingReference,
            String origin,
            String destination,
            UUID startingParticipantId,
            UUID actorId,
            Instant custodyStartedAt) {
        UUID shipmentId = UUID.randomUUID();
        UUID correlationId = UUID.randomUUID();
        ShipmentCreated event = ShipmentCreated.now(
                shipmentId,
                tenantId,
                actorId,
                correlationId,
                requireText(trackingReference, "Tracking reference"),
                requireText(origin, "Origin"),
                requireText(destination, "Destination"),
                requireValue(startingParticipantId, "Starting participant"),
                requireValue(custodyStartedAt, "Custody start time"));
        Shipment shipment = new Shipment(
                shipmentId,
                tenantId,
                trackingReference,
                origin,
                destination,
                ShipmentStatus.IN_TRANSIT,
                List.of(CustodyTransfer.open(startingParticipantId, custodyStartedAt)),
                correlationId,
                event.eventId(),
                0);
        shipment.domainEvents.add(event);
        return shipment;
    }

    public static Shipment rehydrate(
            UUID id,
            UUID tenantId,
            String trackingReference,
            String origin,
            String destination,
            ShipmentStatus status,
            List<CustodyTransfer> custodyTimeline,
            UUID correlationId,
            UUID lastEventId,
            int version) {
        return new Shipment(
                id,
                tenantId,
                trackingReference,
                origin,
                destination,
                status,
                custodyTimeline,
                correlationId,
                lastEventId,
                version);
    }

    public void transferCustody(UUID toParticipantId, UUID actorId, Instant transferredAt) {
        requireInTransit();
        CustodyTransfer activeWindow = activeWindow();
        requireValue(toParticipantId, "Destination participant");
        requireValue(transferredAt, "Transfer time");
        if (activeWindow.participantId().equals(toParticipantId)) {
            throw new IllegalArgumentException("Custody is already held by that participant");
        }

        replaceWindow(activeWindow.close(transferredAt));
        custodyTimeline.add(CustodyTransfer.open(toParticipantId, transferredAt));
        CustodyTransferred event = CustodyTransferred.now(
                id,
                tenantId,
                actorId,
                correlationId,
                lastEventId,
                activeWindow.participantId(),
                toParticipantId,
                transferredAt);
        lastEventId = event.eventId();
        domainEvents.add(event);
        validateTimeline();
    }

    public void complete(UUID actorId, Instant completedAt) {
        requireInTransit();
        CustodyTransfer activeWindow = activeWindow();
        replaceWindow(activeWindow.close(requireValue(completedAt, "Completion time")));
        status = ShipmentStatus.COMPLETED;
        ShipmentCompleted event = ShipmentCompleted.now(
                id,
                tenantId,
                actorId,
                correlationId,
                lastEventId,
                activeWindow.participantId(),
                completedAt);
        lastEventId = event.eventId();
        domainEvents.add(event);
        validateTimeline();
    }

    public List<DomainEvent> pullDomainEvents() {
        List<DomainEvent> events = List.copyOf(domainEvents);
        domainEvents.clear();
        return events;
    }

    public UUID id() {
        return id;
    }

    public UUID tenantId() {
        return tenantId;
    }

    public String trackingReference() {
        return trackingReference;
    }

    public String origin() {
        return origin;
    }

    public String destination() {
        return destination;
    }

    public ShipmentStatus status() {
        return status;
    }

    public List<CustodyTransfer> custodyTimeline() {
        return custodyTimeline.stream()
                .sorted(Comparator.comparing(CustodyTransfer::startedAt))
                .toList();
    }

    public UUID correlationId() {
        return correlationId;
    }

    public UUID lastEventId() {
        return lastEventId;
    }

    public int version() {
        return version;
    }

    private void requireInTransit() {
        if (status != ShipmentStatus.IN_TRANSIT) {
            throw new IllegalStateException("Completed shipment cannot be modified");
        }
    }

    private CustodyTransfer activeWindow() {
        return custodyTimeline.stream()
                .filter(CustodyTransfer::active)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("In-transit shipment must have active custody"));
    }

    private void replaceWindow(CustodyTransfer replacement) {
        custodyTimeline.replaceAll(window -> window.id().equals(replacement.id()) ? replacement : window);
    }

    private void validateTimeline() {
        List<CustodyTransfer> sorted = custodyTimeline();
        long activeWindows = sorted.stream().filter(CustodyTransfer::active).count();
        if (status == ShipmentStatus.IN_TRANSIT && activeWindows != 1) {
            throw new IllegalStateException("In-transit shipment must have exactly one active custody window");
        }
        if (status == ShipmentStatus.COMPLETED && activeWindows != 0) {
            throw new IllegalStateException("Completed shipment cannot have active custody");
        }
        for (int index = 1; index < sorted.size(); index++) {
            CustodyTransfer previous = sorted.get(index - 1);
            CustodyTransfer current = sorted.get(index);
            if (previous.endedAt() == null || previous.endedAt().isAfter(current.startedAt())) {
                throw new IllegalArgumentException("Custody windows cannot overlap");
            }
        }
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value.trim();
    }

    private static <T> T requireValue(T value, String field) {
        if (value == null) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value;
    }
}
