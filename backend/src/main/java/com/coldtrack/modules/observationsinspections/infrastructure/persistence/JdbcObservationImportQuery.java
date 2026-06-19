package com.coldtrack.modules.observationsinspections.infrastructure.persistence;

import com.coldtrack.modules.observationsinspections.application.ObservationImportQuery;
import com.coldtrack.modules.observationsinspections.application.ObservationImportRowView;
import com.coldtrack.modules.observationsinspections.application.ObservationImportView;
import com.coldtrack.modules.observationsinspections.domain.ObservationImportRow;
import com.coldtrack.shared.contracts.ObservationBatchSnapshot;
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
public class JdbcObservationImportQuery implements ObservationImportQuery {

    private final JdbcTemplate jdbcTemplate;

    public JdbcObservationImportQuery(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public Optional<ObservationImportView> readImport(
            UUID tenantId,
            UUID shipmentId,
            UUID batchId,
            int offset,
            int limit) {
        return readBatch(tenantId, shipmentId, batchId)
                .map(batch -> toView(batch, readRows(tenantId, batchId, offset, limit + 1), offset, limit));
    }

    @Override
    public Optional<ObservationBatchSnapshot> readBatchSnapshot(UUID tenantId, UUID batchId) {
        return readBatch(tenantId, null, batchId)
                .map(batch -> new ObservationBatchSnapshot(
                        batch.batchId(),
                        batch.tenantId(),
                        batch.shipmentId(),
                        batch.rawFileChecksum(),
                        batch.status(),
                        batch.totalRowCount(),
                        batch.normalizedRowCount(),
                        batch.rejectedRowCount(),
                        batch.duplicateRowCount(),
                        batch.receivedAt(),
                        batch.completedAt(),
                        readAllRowSnapshots(tenantId, batchId),
                        readObservationSnapshots(tenantId, batchId)));
    }

    private ObservationImportView toView(BatchRecord batch, List<ObservationImportRow> rows, int offset, int limit) {
        boolean hasNext = rows.size() > limit;
        List<ObservationImportRowView> rowViews = rows.stream()
                .limit(limit)
                .map(ObservationImportRowView::from)
                .toList();
        return new ObservationImportView(
                batch.batchId(),
                batch.shipmentId(),
                batch.status(),
                batch.rawFileChecksum(),
                batch.totalRowCount(),
                batch.normalizedRowCount(),
                batch.rejectedRowCount(),
                batch.duplicateRowCount(),
                batch.receivedAt(),
                batch.completedAt(),
                rowViews,
                page(offset, limit),
                limit,
                hasNext);
    }

    private Optional<BatchRecord> readBatch(UUID tenantId, UUID shipmentId, UUID batchId) {
        String sql = "SELECT batch_id, tenant_id, shipment_id, raw_file_checksum, status, "
                + "total_row_count, normalized_row_count, rejected_row_count, duplicate_row_count, "
                + "received_at, completed_at "
                + "FROM observationsinspections_import_batches WHERE tenant_id = ? AND batch_id = ?";
        if (shipmentId != null) {
            sql += " AND shipment_id = ?";
            return jdbcTemplate.query(sql, (resultSet, rowNum) -> mapBatch(resultSet), tenantId, batchId, shipmentId)
                    .stream()
                    .findFirst();
        }
        return jdbcTemplate.query(sql, (resultSet, rowNum) -> mapBatch(resultSet), tenantId, batchId)
                .stream()
                .findFirst();
    }

    private List<ObservationImportRow> readRows(UUID tenantId, UUID batchId, int offset, int limit) {
        return jdbcTemplate.query(
                "SELECT import_row_id, tenant_id, batch_id, row_number, raw_content, occurred_at_raw, "
                        + "temperature_c_raw, source_reference, outcome, rejection_reason, observation_id "
                        + "FROM observationsinspections_import_rows "
                        + "WHERE tenant_id = ? AND batch_id = ? "
                        + "ORDER BY row_number ASC OFFSET ? LIMIT ?",
                (resultSet, rowNum) -> JdbcObservationImportBatchRepository.mapRow(resultSet),
                tenantId,
                batchId,
                offset,
                limit);
    }

    private List<ObservationBatchSnapshot.ImportRowSnapshot> readAllRowSnapshots(UUID tenantId, UUID batchId) {
        return jdbcTemplate.query(
                "SELECT import_row_id, tenant_id, batch_id, row_number, raw_content, occurred_at_raw, "
                        + "temperature_c_raw, source_reference, outcome, rejection_reason, observation_id "
                        + "FROM observationsinspections_import_rows "
                        + "WHERE tenant_id = ? AND batch_id = ? "
                        + "ORDER BY row_number ASC",
                (resultSet, rowNum) -> toRowSnapshot(JdbcObservationImportBatchRepository.mapRow(resultSet)),
                tenantId,
                batchId);
    }

    private List<ObservationBatchSnapshot.ObservationSnapshot> readObservationSnapshots(UUID tenantId, UUID batchId) {
        return jdbcTemplate.query(
                "SELECT observation_id, import_row_id, type, temperature_c, source, source_reference, "
                        + "occurred_at, recorded_at "
                        + "FROM observationsinspections_observations "
                        + "WHERE tenant_id = ? AND batch_id = ? "
                        + "ORDER BY occurred_at ASC, observation_id ASC",
                (resultSet, rowNum) -> new ObservationBatchSnapshot.ObservationSnapshot(
                        resultSet.getObject("observation_id", UUID.class),
                        resultSet.getObject("import_row_id", UUID.class),
                        resultSet.getString("type"),
                        resultSet.getBigDecimal("temperature_c"),
                        resultSet.getString("source"),
                        resultSet.getString("source_reference"),
                        resultSet.getTimestamp("occurred_at").toInstant(),
                        resultSet.getTimestamp("recorded_at").toInstant()),
                tenantId,
                batchId);
    }

    private ObservationBatchSnapshot.ImportRowSnapshot toRowSnapshot(ObservationImportRow row) {
        return new ObservationBatchSnapshot.ImportRowSnapshot(
                row.id(),
                row.rowNumber().value(),
                row.rawContent().value(),
                row.occurredAtRaw(),
                row.temperatureCelsiusRaw(),
                row.sourceReference() == null ? null : row.sourceReference().value(),
                row.outcome().name(),
                row.rejectionReason() == null ? null : row.rejectionReason().name(),
                row.observationId());
    }

    private BatchRecord mapBatch(ResultSet resultSet) throws SQLException {
        return new BatchRecord(
                resultSet.getObject("batch_id", UUID.class),
                resultSet.getObject("tenant_id", UUID.class),
                resultSet.getObject("shipment_id", UUID.class),
                resultSet.getString("raw_file_checksum"),
                resultSet.getString("status"),
                resultSet.getInt("total_row_count"),
                resultSet.getInt("normalized_row_count"),
                resultSet.getInt("rejected_row_count"),
                resultSet.getInt("duplicate_row_count"),
                resultSet.getTimestamp("received_at").toInstant(),
                instantOrNull(resultSet, "completed_at"));
    }

    private int page(int offset, int limit) {
        return limit <= 0 ? 0 : offset / limit;
    }

    private Instant instantOrNull(ResultSet resultSet, String columnName) throws SQLException {
        Timestamp timestamp = resultSet.getTimestamp(columnName);
        return timestamp == null ? null : timestamp.toInstant();
    }

    private record BatchRecord(
            UUID batchId,
            UUID tenantId,
            UUID shipmentId,
            String rawFileChecksum,
            String status,
            int totalRowCount,
            int normalizedRowCount,
            int rejectedRowCount,
            int duplicateRowCount,
            Instant receivedAt,
            Instant completedAt) {
    }
}
