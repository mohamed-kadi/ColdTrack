package com.coldtrack.modules.observationsinspections.infrastructure.csv;

import com.coldtrack.modules.observationsinspections.application.CsvObservationParser;
import com.coldtrack.modules.observationsinspections.application.ParsedCsvObservationFile;
import com.coldtrack.modules.observationsinspections.application.ParsedCsvObservationRow;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Component;

@Component
public class CommonsCsvObservationParser implements CsvObservationParser {

    private static final String OCCURRED_AT = "occurred_at";
    private static final String TEMPERATURE_C = "temperature_c";
    private static final String SOURCE_REFERENCE = "source_reference";

    @Override
    public ParsedCsvObservationFile parse(byte[] fileContent) {
        if (fileContent == null || fileContent.length == 0) {
            throw new IllegalArgumentException("Observation CSV file is required");
        }

        String content = new String(fileContent, StandardCharsets.UTF_8);
        List<String> rawDataLines = rawDataLines(content);
        CSVFormat format = CSVFormat.DEFAULT.builder()
                .setHeader()
                .setSkipHeaderRecord(true)
                .setIgnoreEmptyLines(false)
                .setTrim(false)
                .build();

        try (CSVParser parser = format.parse(new StringReader(content))) {
            requireHeaders(parser.getHeaderMap());
            List<ParsedCsvObservationRow> rows = new ArrayList<>();
            for (CSVRecord record : parser) {
                int rowNumber = Math.toIntExact(record.getRecordNumber());
                rows.add(new ParsedCsvObservationRow(
                        rowNumber,
                        rawContent(rawDataLines, rowNumber),
                        nullable(record, OCCURRED_AT),
                        nullable(record, TEMPERATURE_C),
                        nullable(record, SOURCE_REFERENCE)));
            }
            return new ParsedCsvObservationFile(rows);
        } catch (IOException exception) {
            throw new IllegalArgumentException("Observation CSV could not be parsed", exception);
        }
    }

    private void requireHeaders(Map<String, Integer> headers) {
        if (headers == null || !headers.containsKey(OCCURRED_AT) || !headers.containsKey(TEMPERATURE_C)) {
            throw new IllegalArgumentException("Observation CSV requires occurred_at and temperature_c headers");
        }
    }

    private String nullable(CSVRecord record, String header) {
        if (!record.isMapped(header) || !record.isSet(header)) {
            return null;
        }
        return record.get(header);
    }

    private String rawContent(List<String> rawDataLines, int rowNumber) {
        int index = rowNumber - 1;
        if (index >= 0 && index < rawDataLines.size()) {
            return rawDataLines.get(index);
        }
        return "";
    }

    private List<String> rawDataLines(String content) {
        String[] lines = content.split("\\R", -1);
        List<String> allLines = new ArrayList<>(Arrays.asList(lines));
        if (!allLines.isEmpty() && allLines.get(allLines.size() - 1).isEmpty()) {
            allLines.remove(allLines.size() - 1);
        }
        if (allLines.isEmpty()) {
            return List.of();
        }
        return List.copyOf(allLines.subList(1, allLines.size()));
    }
}
