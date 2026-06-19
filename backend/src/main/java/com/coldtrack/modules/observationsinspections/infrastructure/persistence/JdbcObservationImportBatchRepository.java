package com.coldtrack.modules.observationsinspections.infrastructure.persistence;

import com.coldtrack.modules.observationsinspections.domain.CsvFileChecksum;
import com.coldtrack.modules.observationsinspections.domain.ImportBatchStatus;
import com.coldtrack.modules.observationsinspections.domain.ImportRejectionReason;
import com.coldtrack.modules.observationsinspections.domain.ImportRowCounts;
import com.coldtrack.modules.observationsinspections.domain.ImportRowNumber;
import com.coldtrack.modules.observationsinspections.domain.ImportRowOutcome;
import com.coldtrack.modules.observationsinspections.domain.ObservationImportBatch;
import com.coldtrack.modules.observationsinspections.domain.ObservationImportBatchRepository;
import com.coldtrack.modules.observationsinspections.domain.ObservationImportRow;
import com.coldtrack.modules.observationsinspections.domain.RawCsvRow;
import com.coldtrack.modules.observationsinspections.domain.SourceReference;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcObservationImportBatchRepository implements ObservationImportBatchRepository {

    private final JdbcTemplate jdbcTemplate;

    public JdbcObservationImportBatchRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void append(ObservationImportBatch batch) {
        ImportRowCounts counts = batch.rowCounts();
        jdbcTemplate.update(
                "INSERT INTO observationsinspections_import_batches "
                        + "(batch_id, tenant_id, shipment_id, idempotency_key, raw_file_checksum, status, "
                        + "total_row_count, normalized_row_count, rejected_row_count, duplicate_row_count, "
                        + "correlation_id, actor_id, received_at, completed_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) "
                        + "ON CONFLICT (batch_id) DO UPDATE SET "
                        + "status = EXCLUDED.status, "
                        + "total_row_count = EXCLUDED.total_row_count, "
                        + "normalized_row_count = EXCLUDED.normalized_row_count, "
                        + "rejected_row_count = EXCLUDED.rejected_row_count, "
                        + "duplicate_row_count = EXCLUDED.duplicate_row_count, "
                        + "completed_at = EXCLUDED.completed_at",
                batch.id(),
                batch.tenantId(),
                batch.shipmentId(),
                batch.idempotencyKey(),
                batch.checksum().value(),
                batch.status().name(),
                counts.total(),
                counts.normalized(),
                counts.rejected(),
                counts.duplicate(),
                batch.correlationId(),
                batch.actorId(),
                Timestamp.from(batch.receivedAt()),
                timestampOrNull(batch.completedAt()));
    }

    @Override
    public void appendRow(ObservationImportRow row) {
        jdbcTemplate.update(
                "INSERT INTO observationsinspections_import_rows "
                        + "(import_row_id, tenant_id, batch_id, row_number, raw_content, occurred_at_raw, "
                        + "temperature_c_raw, source_reference, outcome, rejection_reason, observation_id) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                row.id(),
                row.tenantId(),
                row.batchId(),
                row.rowNumber().value(),
                row.rawContent().value(),
                row.occurredAtRaw(),
                row.temperatureCelsiusRaw(),
                row.sourceReference() == null ? null : row.sourceReference().value(),
                row.outcome().name(),
                row.rejectionReason() == null ? null : row.rejectionReason().name(),
                row.observationId());
    }

    @Override
    public Optional<ObservationImportBatch> readById(UUID tenantId, UUID batchId) {
        return jdbcTemplate.query(
                        "SELECT batch_id, tenant_id, shipment_id, idempotency_key, raw_file_checksum, status, "
                                + "correlation_id, actor_id, received_at, completed_at "
                                + "FROM observationsinspections_import_batches "
                                + "WHERE tenant_id = ? AND batch_id = ?",
                        (resultSet, rowNum) -> mapBatch(resultSet, readRows(tenantId, batchId)),
                        tenantId,
                        batchId)
                .stream()
                .findFirst();
    }

    private List<ObservationImportRow> readRows(UUID tenantId, UUID batchId) {
        return jdbcTemplate.query(
                "SELECT import_row_id, tenant_id, batch_id, row_number, raw_content, occurred_at_raw, "
                        + "temperature_c_raw, source_reference, outcome, rejection_reason, observation_id "
                        + "FROM observationsinspections_import_rows "
                        + "WHERE tenant_id = ? AND batch_id = ? "
                        + "ORDER BY row_number ASC",
                (resultSet, rowNum) -> mapRow(resultSet),
                tenantId,
                batchId);
    }

    private ObservationImportBatch mapBatch(ResultSet resultSet, List<ObservationImportRow> rows) throws SQLException {
        return ObservationImportBatch.rehydrate(
                resultSet.getObject("batch_id", UUID.class),
                resultSet.getObject("tenant_id", UUID.class),
                resultSet.getObject("shipment_id", UUID.class),
                resultSet.getString("idempotency_key"),
                CsvFileChecksum.of(resultSet.getString("raw_file_checksum")),
                ImportBatchStatus.valueOf(resultSet.getString("status")),
                resultSet.getObject("actor_id", UUID.class),
                resultSet.getObject("correlation_id", UUID.class),
                resultSet.getTimestamp("received_at").toInstant(),
                instantOrNull(resultSet, "completed_at"),
                rows);
    }

    static ObservationImportRow mapRow(ResultSet resultSet) throws SQLException {
        String rejectionReason = resultSet.getString("rejection_reason");
        return new ObservationImportRow(
                resultSet.getObject("import_row_id", UUID.class),
                resultSet.getObject("tenant_id", UUID.class),
                resultSet.getObject("batch_id", UUID.class),
                ImportRowNumber.of(resultSet.getInt("row_number")),
                new RawCsvRow(resultSet.getString("raw_content")),
                resultSet.getString("occurred_at_raw"),
                resultSet.getString("temperature_c_raw"),
                SourceReference.ofNullable(resultSet.getString("source_reference")),
                ImportRowOutcome.valueOf(resultSet.getString("outcome")),
                rejectionReason == null ? null : ImportRejectionReason.valueOf(rejectionReason),
                resultSet.getObject("observation_id", UUID.class));
    }

    private Timestamp timestampOrNull(Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }

    private static Instant instantOrNull(ResultSet resultSet, String columnName) throws SQLException {
        Timestamp timestamp = resultSet.getTimestamp(columnName);
        return timestamp == null ? null : timestamp.toInstant();
    }
}
