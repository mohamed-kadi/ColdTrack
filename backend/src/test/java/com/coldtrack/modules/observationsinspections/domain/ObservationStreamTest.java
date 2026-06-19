package com.coldtrack.modules.observationsinspections.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.coldtrack.modules.observationsinspections.domain.events.ObservationRecorded;
import com.coldtrack.shared.events.DomainEvent;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ObservationStreamTest {

    private static final UUID TENANT_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID SHIPMENT_ID = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID ACTOR_ID = UUID.fromString("00000000-0000-0000-0000-000000000003");
    private static final UUID CORRELATION_ID = UUID.fromString("00000000-0000-0000-0000-000000000004");

    @Test
    void appendsOneObservationUsingOnlyTheNewFactAndEmitsRecordedEvent() {
        ObservationStream stream = ObservationStream.forShipment(TENANT_ID, SHIPMENT_ID);
        Observation observation = observation(TENANT_ID, SHIPMENT_ID);

        Observation appended = stream.append(observation, ACTOR_ID, CORRELATION_ID, null);

        assertThat(appended).isSameAs(observation);
        List<DomainEvent> events = stream.pullDomainEvents();
        assertThat(events).hasSize(1);
        assertThat(events.get(0)).isInstanceOf(ObservationRecorded.class);
        ObservationRecorded event = (ObservationRecorded) events.get(0);
        assertThat(event.eventType()).isEqualTo("ObservationRecorded");
        assertThat(event.eventVersion()).isEqualTo(1);
        assertThat(event.tenantId()).isEqualTo(TENANT_ID);
        assertThat(event.actorId()).isEqualTo(ACTOR_ID);
        assertThat(event.aggregateId()).isEqualTo(SHIPMENT_ID);
        assertThat(event.correlationId()).isEqualTo(CORRELATION_ID);
        assertThat(event.shipmentId()).isEqualTo(SHIPMENT_ID);
        assertThat(event.temperatureCelsius()).isEqualByComparingTo("2.4000");
    }

    @Test
    void rejectsObservationForAnotherShipmentWithoutInspectingHistory() {
        ObservationStream stream = ObservationStream.forShipment(TENANT_ID, SHIPMENT_ID);
        Observation wrongShipment = observation(TENANT_ID, UUID.randomUUID());

        assertThatThrownBy(() -> stream.append(wrongShipment, ACTOR_ID, CORRELATION_ID, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("stream tenant and shipment");
        assertThat(stream.pullDomainEvents()).isEmpty();
    }

    private Observation observation(UUID tenantId, UUID shipmentId) {
        return Observation.csvTemperature(
                tenantId,
                shipmentId,
                UUID.randomUUID(),
                UUID.randomUUID(),
                TemperatureCelsius.of(new BigDecimal("2.4")),
                SourceReference.ofNullable("logger-a"),
                Instant.parse("2026-05-30T08:00:00Z"),
                Instant.parse("2026-05-30T08:00:01Z"));
    }
}
