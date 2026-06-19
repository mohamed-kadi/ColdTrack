package com.coldtrack.modules.shipmentcustody;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.coldtrack.modules.shipmentcustody.domain.Shipment;
import com.coldtrack.modules.shipmentcustody.domain.ShipmentStatus;
import com.coldtrack.modules.shipmentcustody.domain.events.CustodyTransferred;
import com.coldtrack.modules.shipmentcustody.domain.events.ShipmentCompleted;
import com.coldtrack.modules.shipmentcustody.domain.events.ShipmentCreated;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ShipmentTest {

    private static final Instant STARTED_AT = Instant.parse("2026-05-30T08:00:00Z");
    private static final Instant TRANSFERRED_AT = Instant.parse("2026-05-30T10:00:00Z");
    private static final Instant COMPLETED_AT = Instant.parse("2026-05-30T12:00:00Z");

    @Test
    void reconstructsChronologicalCustodyTimelineAndEventLineage() {
        UUID firstParticipant = UUID.randomUUID();
        UUID secondParticipant = UUID.randomUUID();
        Shipment shipment = createShipment(firstParticipant);

        ShipmentCreated created = (ShipmentCreated) shipment.pullDomainEvents().get(0);
        shipment.transferCustody(secondParticipant, UUID.randomUUID(), TRANSFERRED_AT);
        CustodyTransferred transferred = (CustodyTransferred) shipment.pullDomainEvents().get(0);
        shipment.complete(UUID.randomUUID(), COMPLETED_AT);
        ShipmentCompleted completed = (ShipmentCompleted) shipment.pullDomainEvents().get(0);

        assertThat(shipment.status()).isEqualTo(ShipmentStatus.COMPLETED);
        assertThat(shipment.custodyTimeline()).hasSize(2);
        assertThat(shipment.custodyTimeline().get(0).participantId()).isEqualTo(firstParticipant);
        assertThat(shipment.custodyTimeline().get(0).endedAt()).isEqualTo(TRANSFERRED_AT);
        assertThat(shipment.custodyTimeline().get(1).participantId()).isEqualTo(secondParticipant);
        assertThat(shipment.custodyTimeline().get(1).endedAt()).isEqualTo(COMPLETED_AT);
        assertThat(transferred.correlationId()).isEqualTo(created.correlationId());
        assertThat(transferred.causationId()).isEqualTo(created.eventId());
        assertThat(completed.causationId()).isEqualTo(transferred.eventId());
    }

    @Test
    void rejectsBackwardCustodyTransfer() {
        Shipment shipment = createShipment(UUID.randomUUID());

        assertThatThrownBy(() -> shipment.transferCustody(
                UUID.randomUUID(),
                UUID.randomUUID(),
                STARTED_AT.minusSeconds(1)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("cannot end before");
    }

    @Test
    void rejectsChangesAfterCompletion() {
        Shipment shipment = createShipment(UUID.randomUUID());
        shipment.pullDomainEvents();
        shipment.complete(UUID.randomUUID(), COMPLETED_AT);

        assertThatThrownBy(() -> shipment.transferCustody(
                UUID.randomUUID(),
                UUID.randomUUID(),
                COMPLETED_AT.plusSeconds(1)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("cannot be modified");
    }

    private Shipment createShipment(UUID participantId) {
        return Shipment.create(
                UUID.randomUUID(),
                "CT-TEST-001",
                "Supplier warehouse",
                "Retail dock",
                participantId,
                UUID.randomUUID(),
                STARTED_AT);
    }
}
