package com.coldtrack.modules.observationsinspections.application;

import java.util.List;

public record ParsedCsvObservationFile(List<ParsedCsvObservationRow> rows) {

    public ParsedCsvObservationFile {
        if (rows == null) {
            throw new IllegalArgumentException("Parsed CSV rows are required");
        }
        rows = List.copyOf(rows);
    }
}
