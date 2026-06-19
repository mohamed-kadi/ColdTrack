package com.coldtrack.modules.shipmentcustody.application;

import com.coldtrack.modules.shipmentcustody.domain.CustodyTransfer;
import java.time.Instant;
import java.util.UUID;

public record CustodyTransferView(
        UUID id,
        UUID participantId,
        Instant startedAt,
        Instant endedAt) {

    public static CustodyTransferView from(CustodyTransfer custodyTransfer) {
        return new CustodyTransferView(
                custodyTransfer.id(),
                custodyTransfer.participantId(),
                custodyTransfer.startedAt(),
                custodyTransfer.endedAt());
    }
}
