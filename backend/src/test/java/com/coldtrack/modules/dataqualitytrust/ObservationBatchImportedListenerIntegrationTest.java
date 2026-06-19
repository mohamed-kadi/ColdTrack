package com.coldtrack.modules.dataqualitytrust;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.coldtrack.modules.observationsinspections.domain.CsvFileChecksum;
import com.coldtrack.modules.observationsinspections.domain.ImportRowCounts;
import com.coldtrack.modules.observationsinspections.domain.events.ObservationBatchImported;
import com.coldtrack.platform.outbox.RelayedOutboxEvent;
import com.coldtrack.testsupport.PostgresIntegrationSupport;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;

class ObservationBatchImportedListenerIntegrationTest extends PostgresIntegrationSupport {

    private static final UUID TENANT_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID SHIPMENT_ID = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID BATCH_ID = UUID.fromString("00000000-0000-0000-0000-000000000003");
    private static final UUID ACTOR_ID = UUID.fromString("00000000-0000-0000-0000-000000000004");
    private static final UUID CORRELATION_ID = UUID.fromString("00000000-0000-0000-0000-000000000005");
    private static final Instant COMPLETED_AT = Instant.parse("2026-05-30T08:01:00Z");
    private static final CsvFileChecksum CHECKSUM = CsvFileChecksum.of(
            "eeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeee");

    @Autowired
    private ApplicationEventPublisher eventPublisher;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void duplicateRelayedBatchEventCreatesOneAssessmentAndOneQualityOutboxSet() throws Exception {
        seedCompletedEmptyBatch(BATCH_ID);
        RelayedOutboxEvent event = relayedBatchEvent(BATCH_ID);

        eventPublisher.publishEvent(event);
        eventPublisher.publishEvent(event);

        assertThat(count("dataqualitytrust_processed_events")).isEqualTo(1);
        assertThat(count("dataqualitytrust_quality_assessments")).isEqualTo(1);
        assertThat(count("dataqualitytrust_anomalies")).isZero();
        assertThat(jdbcTemplate.queryForList(
                        "SELECT event_type FROM dataqualitytrust_outbox_events",
                        String.class))
                .containsExactly("QualityAssessmentCompleted");
    }

    @Test
    void technicalFailureRollsBackProcessedEventClaimAssessmentAndOutboxRows() throws Exception {
        RelayedOutboxEvent event = relayedBatchEvent(UUID.fromString("00000000-0000-0000-0000-000000000999"));

        assertThatThrownBy(() -> eventPublisher.publishEvent(event))
                .isInstanceOf(NoSuchElementException.class)
                .hasMessageContaining("Observation import batch not found");

        assertThat(count("dataqualitytrust_processed_events")).isZero();
        assertThat(count("dataqualitytrust_quality_assessments")).isZero();
        assertThat(count("dataqualitytrust_anomalies")).isZero();
        assertThat(count("dataqualitytrust_outbox_events")).isZero();
    }

    private void seedCompletedEmptyBatch(UUID batchId) {
        jdbcTemplate.update(
                "INSERT INTO observationsinspections_import_batches "
                        + "(batch_id, tenant_id, shipment_id, idempotency_key, raw_file_checksum, status, "
                        + "total_row_count, normalized_row_count, rejected_row_count, duplicate_row_count, "
                        + "correlation_id, actor_id, received_at, completed_at) "
                        + "VALUES (?, ?, ?, 'listener-key', ?, 'COMPLETED', 0, 0, 0, 0, ?, ?, ?, ?)",
                batchId,
                TENANT_ID,
                SHIPMENT_ID,
                CHECKSUM.value(),
                CORRELATION_ID,
                ACTOR_ID,
                Timestamp.from(COMPLETED_AT.minusSeconds(60)),
                Timestamp.from(COMPLETED_AT));
    }

    private RelayedOutboxEvent relayedBatchEvent(UUID batchId) throws Exception {
        ObservationBatchImported event = ObservationBatchImported.now(
                batchId,
                TENANT_ID,
                ACTOR_ID,
                CORRELATION_ID,
                SHIPMENT_ID,
                CHECKSUM,
                new ImportRowCounts(0, 0, 0, 0),
                COMPLETED_AT);
        return new RelayedOutboxEvent(
                "observationsinspections_outbox_events",
                event.eventId(),
                event.aggregateId(),
                event.eventType(),
                event.eventVersion(),
                event.tenantId(),
                event.actorId(),
                event.correlationId(),
                event.causationId(),
                objectMapper.writeValueAsString(event),
                event.occurredAt(),
                event.recordedAt());
    }

    private int count(String table) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
    }
}
