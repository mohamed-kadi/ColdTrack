package com.coldtrack.modules.observationsinspections.application;

public interface CsvObservationParser {

    ParsedCsvObservationFile parse(byte[] fileContent);
}
