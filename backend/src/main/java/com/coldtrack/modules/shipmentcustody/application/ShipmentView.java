package com.coldtrack.modules.shipmentcustody.application;

import com.coldtrack.modules.shipmentcustody.domain.CustodyTransfer;
import com.coldtrack.modules.shipmentcustody.domain.Shipment;
import com.coldtrack.modules.shipmentcustody.domain.ShipmentStatus;
import java.util.List;
import java.util.UUID;

public record ShipmentView(
        UUID id,
        String trackingReference,
        String origin,
        String destination,
        ShipmentStatus status,
        UUID currentCustodianId,
        List<CustodyTransferView> custodyTimeline) {

    public static ShipmentView from(Shipment shipment) {
        List<CustodyTransfer> timeline = shipment.custodyTimeline();
        UUID currentCustodianId = timeline.stream()
                .filter(CustodyTransfer::active)
                .map(CustodyTransfer::participantId)
                .findFirst()
                .orElse(null);
        return new ShipmentView(
                shipment.id(),
                shipment.trackingReference(),
                shipment.origin(),
                shipment.destination(),
                shipment.status(),
                currentCustodianId,
                timeline.stream().map(CustodyTransferView::from).toList());
    }
}
