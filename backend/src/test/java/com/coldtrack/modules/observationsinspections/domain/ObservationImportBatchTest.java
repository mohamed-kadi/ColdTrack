package com.coldtrack.modules.observationsinspections.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.coldtrack.modules.observationsinspections.domain.events.ObservationBatchImported;
import com.coldtrack.shared.events.DomainEvent;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ObservationImportBatchTest {

    private static final UUID TENANT_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID SHIPMENT_ID = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID ACTOR_ID = UUID.fromString("00000000-0000-0000-0000-000000000003");
    private static final UUID CORRELATION_ID = UUID.fromString("00000000-0000-0000-0000-000000000004");
    private static final Instant RECEIVED_AT = Instant.parse("2026-05-30T08:00:00Z");
    private static final CsvFileChecksum CHECKSUM = CsvFileChecksum.of(
            "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa");

    @Test
    void completesOnlyAfterTerminalRowsAndEmitsOneBatchImportedEvent() {
        ObservationImportBatch batch = batch();
        batch.startProcessing();

        UUID normalizedObservationId = UUID.randomUUID();
        batch.recordRow(ObservationImportRow.normalized(
                UUID.randomUUID(),
                TENANT_ID,
                batch.id(),
                ImportRowNumber.of(1),
                new RawCsvRow("2026-05-30T08:00:00Z,2.4,logger-a"),
                "2026-05-30T08:00:00Z",
                "2.4",
                SourceReference.ofNullable("logger-a"),
                normalizedObservationId));
        batch.recordRow(ObservationImportRow.rejected(
                UUID.randomUUID(),
                TENANT_ID,
                batch.id(),
                ImportRowNumber.of(2),
                new RawCsvRow(",2.5,logger-b"),
                "",
                "2.5",
                SourceReference.ofNullable("logger-b"),
                ImportRejectionReason.MISSING_TIMESTAMP));
        batch.recordRow(ObservationImportRow.duplicate(
                UUID.randomUUID(),
                TENANT_ID,
                batch.id(),
                ImportRowNumber.of(3),
                new RawCsvRow("2026-05-30T08:00:00Z,2.4,logger-a"),
                "2026-05-30T08:00:00Z",
                "2.4",
                SourceReference.ofNullable("logger-a")));

        batch.complete(Instant.parse("2026-05-30T08:01:00Z"));

        assertThat(batch.status()).isEqualTo(ImportBatchStatus.COMPLETED);
        assertThat(batch.rowCounts()).isEqualTo(new ImportRowCounts(3, 1, 1, 1));
        List<DomainEvent> events = batch.pullDomainEvents();
        assertThat(events).hasSize(1);
        assertThat(events.get(0)).isInstanceOf(ObservationBatchImported.class);
        ObservationBatchImported event = (ObservationBatchImported) events.get(0);
        assertThat(event.eventType()).isEqualTo("ObservationBatchImported");
        assertThat(event.eventVersion()).isEqualTo(1);
        assertThat(event.tenantId()).isEqualTo(TENANT_ID);
        assertThat(event.actorId()).isEqualTo(ACTOR_ID);
        assertThat(event.aggregateId()).isEqualTo(batch.id());
        assertThat(event.correlationId()).isEqualTo(CORRELATION_ID);
        assertThat(event.causationId()).isNull();
        assertThat(event.totalRowCount()).isEqualTo(3);
        assertThat(batch.pullDomainEvents()).isEmpty();
    }

    @Test
    void terminalBatchesAreImmutable() {
        ObservationImportBatch batch = batch();
        batch.startProcessing();
        batch.complete(Instant.parse("2026-05-30T08:01:00Z"));

        assertThatThrownBy(batch::startProcessing)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("immutable");
        assertThatThrownBy(() -> batch.recordRow(ObservationImportRow.duplicate(
                        UUID.randomUUID(),
                        TENANT_ID,
                        batch.id(),
                        ImportRowNumber.of(1),
                        new RawCsvRow("raw"),
                        "2026-05-30T08:00:00Z",
                        "2.4",
                        null)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("immutable");
    }

    @Test
    void rejectsDuplicateRowNumbersAndInvalidTerminalOutcomeShapes() {
        ObservationImportBatch batch = batch();
        batch.startProcessing();
        batch.recordRow(ObservationImportRow.duplicate(
                UUID.randomUUID(),
                TENANT_ID,
                batch.id(),
                ImportRowNumber.of(1),
                new RawCsvRow("raw"),
                "2026-05-30T08:00:00Z",
                "2.4",
                null));

        assertThatThrownBy(() -> batch.recordRow(ObservationImportRow.duplicate(
                        UUID.randomUUID(),
                        TENANT_ID,
                        batch.id(),
                        ImportRowNumber.of(1),
                        new RawCsvRow("raw"),
                        "2026-05-30T08:01:00Z",
                        "2.5",
                        null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("unique");

        assertThatThrownBy(() -> ObservationImportRow.rejected(
                        UUID.randomUUID(),
                        TENANT_ID,
                        batch.id(),
                        ImportRowNumber.of(2),
                        new RawCsvRow("raw"),
                        "",
                        "2.5",
                        null,
                        null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Rejected rows require");
    }

    private ObservationImportBatch batch() {
        return ObservationImportBatch.receive(
                TENANT_ID,
                SHIPMENT_ID,
                "idem-key",
                CHECKSUM,
                ACTOR_ID,
                CORRELATION_ID,
                RECEIVED_AT);
    }
}
