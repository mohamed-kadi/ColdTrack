package com.coldtrack.modules.observationsinspections.domain;

import java.util.Collection;

public record ImportRowCounts(
        int total,
        int normalized,
        int rejected,
        int duplicate) {

    public ImportRowCounts {
        if (total < 0 || normalized < 0 || rejected < 0 || duplicate < 0) {
            throw new IllegalArgumentException("Import row counts cannot be negative");
        }
        if (normalized + rejected + duplicate > total) {
            throw new IllegalArgumentException("Import row outcome counts cannot exceed total rows");
        }
    }

    public static ImportRowCounts from(Collection<ObservationImportRow> rows) {
        int normalized = 0;
        int rejected = 0;
        int duplicate = 0;
        for (ObservationImportRow row : rows) {
            if (row.outcome() == ImportRowOutcome.NORMALIZED) {
                normalized++;
            } else if (row.outcome() == ImportRowOutcome.REJECTED) {
                rejected++;
            } else if (row.outcome() == ImportRowOutcome.DUPLICATE) {
                duplicate++;
            }
        }
        return new ImportRowCounts(rows.size(), normalized, rejected, duplicate);
    }
}
