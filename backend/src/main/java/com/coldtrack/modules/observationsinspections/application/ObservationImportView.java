package com.coldtrack.modules.observationsinspections.application;

import com.coldtrack.modules.observationsinspections.domain.ImportRowCounts;
import com.coldtrack.modules.observationsinspections.domain.ObservationImportBatch;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ObservationImportView(
        UUID batchId,
        UUID shipmentId,
        String status,
        String checksum,
        int totalRowCount,
        int normalizedRowCount,
        int rejectedRowCount,
        int duplicateRowCount,
        Instant receivedAt,
        Instant completedAt,
        List<ObservationImportRowView> rows,
        int page,
        int size,
        boolean hasNext) {

    public ObservationImportView {
        rows = rows == null ? List.of() : List.copyOf(rows);
    }

    public static ObservationImportView from(ObservationImportBatch batch) {
        return from(batch, batch.rows().stream().map(ObservationImportRowView::from).toList(), 0, batch.rows().size(), false);
    }

    public static ObservationImportView from(
            ObservationImportBatch batch,
            List<ObservationImportRowView> rows,
            int page,
            int size,
            boolean hasNext) {
        ImportRowCounts counts = batch.rowCounts();
        return new ObservationImportView(
                batch.id(),
                batch.shipmentId(),
                batch.status().name(),
                batch.checksum().value(),
                counts.total(),
                counts.normalized(),
                counts.rejected(),
                counts.duplicate(),
                batch.receivedAt(),
                batch.completedAt(),
                rows,
                page,
                size,
                hasNext);
    }
}
