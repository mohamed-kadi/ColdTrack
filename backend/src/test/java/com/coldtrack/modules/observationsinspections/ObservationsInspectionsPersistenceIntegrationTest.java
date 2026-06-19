package com.coldtrack.modules.observationsinspections;

import static org.assertj.core.api.Assertions.assertThat;

import com.coldtrack.modules.observationsinspections.application.ObservationImportQuery;
import com.coldtrack.modules.observationsinspections.application.ObservationImportView;
import com.coldtrack.modules.observationsinspections.application.ObservationTimelinePage;
import com.coldtrack.modules.observationsinspections.application.ObservationTimelineQuery;
import com.coldtrack.modules.observationsinspections.domain.CsvFileChecksum;
import com.coldtrack.modules.observationsinspections.domain.ImportBatchStatus;
import com.coldtrack.modules.observationsinspections.domain.ImportRowCounts;
import com.coldtrack.modules.observationsinspections.domain.ImportRowOutcome;
import com.coldtrack.modules.observationsinspections.domain.ObservationImportBatch;
import com.coldtrack.modules.observationsinspections.domain.ObservationImportBatchRepository;
import com.coldtrack.modules.observationsinspections.domain.ObservationNormalizationResult;
import com.coldtrack.modules.observationsinspections.domain.ObservationNormalizer;
import com.coldtrack.modules.observationsinspections.domain.ObservationSourceFactKey;
import com.coldtrack.modules.observationsinspections.domain.ObservationStream;
import com.coldtrack.modules.observationsinspections.domain.ObservationStreamRepository;
import com.coldtrack.modules.observationsinspections.domain.ObservationsInspectionsOutbox;
import com.coldtrack.shared.contracts.ObservationBatchSnapshot;
import com.coldtrack.shared.events.DomainEvent;
import com.coldtrack.testsupport.PostgresIntegrationSupport;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

class ObservationsInspectionsPersistenceIntegrationTest extends PostgresIntegrationSupport {

    private static final UUID TENANT_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID SHIPMENT_ID = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID ACTOR_ID = UUID.fromString("00000000-0000-0000-0000-000000000003");
    private static final UUID CORRELATION_ID = UUID.fromString("00000000-0000-0000-0000-000000000004");
    private static final Instant RECEIVED_AT = Instant.parse("2026-05-30T08:00:00Z");
    private static final CsvFileChecksum CHECKSUM = CsvFileChecksum.of(
            "cccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccc");

    @Autowired
    private ObservationImportBatchRepository batchRepository;

    @Autowired
    private ObservationStreamRepository streamRepository;

    @Autowired
    private ObservationsInspectionsOutbox outbox;

    @Autowired
    private ObservationImportQuery importQuery;

    @Autowired
    private ObservationTimelineQuery timelineQuery;

    @Test
    @Transactional
    void persistsImmutableImportEvidenceTimelineSnapshotAndOutboxEvents() {
        ObservationImportBatch batch = ObservationImportBatch.receive(
                TENANT_ID,
                SHIPMENT_ID,
                "idem-observations",
                CHECKSUM,
                ACTOR_ID,
                CORRELATION_ID,
                RECEIVED_AT);
        batch.startProcessing();
        batchRepository.append(batch);
        ObservationStream stream = ObservationStream.forShipment(TENANT_ID, SHIPMENT_ID);

        List<ObservationNormalizationResult> results = normalizeRows(batch, stream);
        batch.complete(RECEIVED_AT.plusSeconds(30));
        batchRepository.append(batch);

        List<DomainEvent> events = new ArrayList<>();
        events.addAll(stream.pullDomainEvents());
        events.addAll(batch.pullDomainEvents());
        outbox.append(events);

        ObservationImportView view = importQuery.readImport(TENANT_ID, SHIPMENT_ID, batch.id(), 0, 10).orElseThrow();
        assertThat(view.status()).isEqualTo(ImportBatchStatus.COMPLETED.name());
        assertThat(new ImportRowCounts(
                view.totalRowCount(),
                view.normalizedRowCount(),
                view.rejectedRowCount(),
                view.duplicateRowCount()))
                .isEqualTo(new ImportRowCounts(4, 2, 1, 1));
        assertThat(view.rows()).extracting(row -> row.outcome())
                .containsExactly("NORMALIZED", "REJECTED", "DUPLICATE", "NORMALIZED");

        ObservationTimelinePage timeline = timelineQuery.readByShipment(TENANT_ID, SHIPMENT_ID, null, null, 0, 10);
        assertThat(timeline.totalCount()).isEqualTo(2);
        assertThat(timeline.observations())
                .extracting(observation -> observation.occurredAt())
                .containsExactly(
                        Instant.parse("2026-05-30T07:59:00Z"),
                        Instant.parse("2026-05-30T08:04:00Z"));

        ObservationBatchSnapshot snapshot = importQuery.readBatchSnapshot(TENANT_ID, batch.id()).orElseThrow();
        assertThat(snapshot.rows()).hasSize(4);
        assertThat(snapshot.observations()).hasSize(2);

        Set<ObservationSourceFactKey> existing = streamRepository.readExistingSourceFactKeys(
                TENANT_ID,
                SHIPMENT_ID,
                Set.of(results.get(0).sourceFactKey()));
        assertThat(existing).containsExactly(results.get(0).sourceFactKey());

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM observationsinspections_outbox_events",
                Integer.class))
                .isEqualTo(3);
        assertThat(jdbcTemplate.queryForList(
                        "SELECT event_type FROM observationsinspections_outbox_events ORDER BY occurred_at, event_type",
                        String.class))
                .contains("ObservationRecorded", "ObservationBatchImported");
    }

    private List<ObservationNormalizationResult> normalizeRows(
            ObservationImportBatch batch,
            ObservationStream stream) {
        ObservationNormalizer normalizer = new ObservationNormalizer();
        Set<ObservationSourceFactKey> knownFacts = new HashSet<>();
        List<ObservationNormalizationResult> results = new ArrayList<>();
        results.add(normalizer.normalize(
                TENANT_ID,
                SHIPMENT_ID,
                batch.id(),
                1,
                "2026-05-30T07:59:00Z,2.4,logger-a",
                "2026-05-30T07:59:00Z",
                "2.4",
                "logger-a",
                RECEIVED_AT,
                knownFacts));
        knownFacts.add(results.get(0).sourceFactKey());
        results.add(normalizer.normalize(
                TENANT_ID,
                SHIPMENT_ID,
                batch.id(),
                2,
                ",2.5,logger-b",
                "",
                "2.5",
                "logger-b",
                RECEIVED_AT,
                knownFacts));
        results.add(normalizer.normalize(
                TENANT_ID,
                SHIPMENT_ID,
                batch.id(),
                3,
                "2026-05-30T07:59:00Z,2.4,logger-a",
                "2026-05-30T07:59:00Z",
                "2.4",
                "logger-a",
                RECEIVED_AT,
                knownFacts));
        results.add(normalizer.normalize(
                TENANT_ID,
                SHIPMENT_ID,
                batch.id(),
                4,
                "2026-05-30T08:04:00Z,2.6,logger-c",
                "2026-05-30T08:04:00Z",
                "2.6",
                "logger-c",
                RECEIVED_AT,
                knownFacts));

        for (ObservationNormalizationResult result : results) {
            batch.recordRow(result.importRow());
            batchRepository.appendRow(result.importRow());
            if (result.observation() != null) {
                stream.append(result.observation(), ACTOR_ID, CORRELATION_ID, null);
                streamRepository.append(result.observation());
                if (result.sourceFactKey() != null) {
                    knownFacts.add(result.sourceFactKey());
                }
            }
        }
        assertThat(results.get(2).importRow().outcome()).isEqualTo(ImportRowOutcome.DUPLICATE);
        return results;
    }
}
