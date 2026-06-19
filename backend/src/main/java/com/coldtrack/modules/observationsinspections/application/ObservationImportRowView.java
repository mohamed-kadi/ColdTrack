package com.coldtrack.modules.observationsinspections.application;

import com.coldtrack.modules.observationsinspections.domain.ObservationImportRow;
import java.util.UUID;

public record ObservationImportRowView(
        UUID importRowId,
        int rowNumber,
        String rawContent,
        String occurredAtRaw,
        String temperatureCelsiusRaw,
        String sourceReference,
        String outcome,
        String rejectionReason,
        UUID observationId) {

    public static ObservationImportRowView from(ObservationImportRow row) {
        return new ObservationImportRowView(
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
}
