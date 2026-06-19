package com.coldtrack.modules.observationsinspections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.coldtrack.testsupport.PostgresIntegrationSupport;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.transaction.support.TransactionTemplate;

class ObservationImmutabilityIntegrationTest extends PostgresIntegrationSupport {

    private static final UUID TENANT_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID SHIPMENT_ID = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID BATCH_ID = UUID.fromString("00000000-0000-0000-0000-000000000003");
    private static final UUID ROW_ID = UUID.fromString("00000000-0000-0000-0000-000000000004");
    private static final UUID OBSERVATION_ID = UUID.fromString("00000000-0000-0000-0000-000000000005");
    private static final UUID ACTOR_ID = UUID.fromString("00000000-0000-0000-0000-000000000006");
    private static final UUID CORRELATION_ID = UUID.fromString("00000000-0000-0000-0000-000000000007");
    private static final Instant NOW = Instant.parse("2026-05-30T08:00:00Z");

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Test
    void databaseRejectsUpdateAndDeleteOfImmutableObservationEvidence() {
        seedCompletedObservationEvidence();

        assertThatThrownBy(() -> jdbcTemplate.update(
                        "UPDATE observationsinspections_import_rows SET raw_content = 'changed' WHERE import_row_id = ?",
                        ROW_ID))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("append-only");
        assertThatThrownBy(() -> jdbcTemplate.update(
                        "DELETE FROM observationsinspections_import_rows WHERE import_row_id = ?",
                        ROW_ID))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("append-only");
        assertThatThrownBy(() -> jdbcTemplate.update(
                        "UPDATE observationsinspections_observations SET temperature_c = 4.2 WHERE observation_id = ?",
                        OBSERVATION_ID))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("append-only");
        assertThatThrownBy(() -> jdbcTemplate.update(
                        "DELETE FROM observationsinspections_observations WHERE observation_id = ?",
                        OBSERVATION_ID))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("append-only");
        assertThatThrownBy(() -> jdbcTemplate.update(
                        "UPDATE observationsinspections_import_batches SET status = 'PROCESSING' WHERE batch_id = ?",
                        BATCH_ID))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("terminal observation import batches are immutable");

        assertThat(jdbcTemplate.queryForObject(
                "SELECT temperature_c FROM observationsinspections_observations WHERE observation_id = ?",
                Double.class,
                OBSERVATION_ID))
                .isEqualTo(2.4d);
    }

    private void seedCompletedObservationEvidence() {
        transactionTemplate.executeWithoutResult(status -> {
            jdbcTemplate.update(
                    "INSERT INTO observationsinspections_import_batches "
                            + "(batch_id, tenant_id, shipment_id, idempotency_key, raw_file_checksum, status, "
                            + "total_row_count, normalized_row_count, rejected_row_count, duplicate_row_count, "
                            + "correlation_id, actor_id, received_at, completed_at) "
                            + "VALUES (?, ?, ?, 'immutability-key', ?, 'COMPLETED', 1, 1, 0, 0, ?, ?, ?, ?)",
                    BATCH_ID,
                    TENANT_ID,
                    SHIPMENT_ID,
                    "dddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddd",
                    CORRELATION_ID,
                    ACTOR_ID,
                    Timestamp.from(NOW),
                    Timestamp.from(NOW.plusSeconds(1)));
            jdbcTemplate.update(
                    "INSERT INTO observationsinspections_import_rows "
                            + "(import_row_id, tenant_id, batch_id, row_number, raw_content, occurred_at_raw, "
                            + "temperature_c_raw, source_reference, outcome, observation_id) "
                            + "VALUES (?, ?, ?, 1, '2026-05-30T08:00:00Z,2.4,logger-a', "
                            + "'2026-05-30T08:00:00Z', '2.4', 'logger-a', 'NORMALIZED', ?)",
                    ROW_ID,
                    TENANT_ID,
                    BATCH_ID,
                    OBSERVATION_ID);
            jdbcTemplate.update(
                    "INSERT INTO observationsinspections_observations "
                            + "(observation_id, tenant_id, shipment_id, batch_id, import_row_id, type, payload, "
                            + "temperature_c, source, source_reference, occurred_at, recorded_at) "
                            + "VALUES (?, ?, ?, ?, ?, 'TEMPERATURE', '{\"temperatureCelsius\":2.4}'::jsonb, "
                            + "2.4, 'CSV_IMPORT', 'logger-a', ?, ?)",
                    OBSERVATION_ID,
                    TENANT_ID,
                    SHIPMENT_ID,
                    BATCH_ID,
                    ROW_ID,
                    Timestamp.from(NOW),
                    Timestamp.from(NOW.plusSeconds(1)));
        });
    }
}
