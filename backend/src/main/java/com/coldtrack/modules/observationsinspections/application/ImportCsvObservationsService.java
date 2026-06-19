package com.coldtrack.modules.observationsinspections.application;

import com.coldtrack.modules.observationsinspections.domain.CsvFileChecksum;
import com.coldtrack.modules.observationsinspections.domain.Observation;
import com.coldtrack.modules.observationsinspections.domain.ObservationImportBatch;
import com.coldtrack.modules.observationsinspections.domain.ObservationImportBatchRepository;
import com.coldtrack.modules.observationsinspections.domain.ObservationImportRow;
import com.coldtrack.modules.observationsinspections.domain.ObservationNormalizationResult;
import com.coldtrack.modules.observationsinspections.domain.ObservationNormalizer;
import com.coldtrack.modules.observationsinspections.domain.ObservationSourceFactKey;
import com.coldtrack.modules.observationsinspections.domain.ObservationStream;
import com.coldtrack.modules.observationsinspections.domain.ObservationStreamRepository;
import com.coldtrack.modules.observationsinspections.domain.ObservationsInspectionsOutbox;
import com.coldtrack.platform.idempotency.CommandIdempotencyService;
import com.coldtrack.shared.contracts.ShipmentQueryContract;
import com.coldtrack.shared.events.DomainEvent;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class ImportCsvObservationsService {

    private static final String COMMAND_TYPE = "ImportCsvObservations";

    private final CsvObservationParser csvObservationParser;
    private final ShipmentQueryContract shipmentQueryContract;
    private final CommandIdempotencyService commandIdempotencyService;
    private final ObservationImportBatchRepository importBatchRepository;
    private final ObservationStreamRepository observationStreamRepository;
    private final ObservationsInspectionsOutbox observationsInspectionsOutbox;
    private final ObservationNormalizer observationNormalizer = new ObservationNormalizer();

    public ImportCsvObservationsService(
            CsvObservationParser csvObservationParser,
            ShipmentQueryContract shipmentQueryContract,
            CommandIdempotencyService commandIdempotencyService,
            ObservationImportBatchRepository importBatchRepository,
            ObservationStreamRepository observationStreamRepository,
            ObservationsInspectionsOutbox observationsInspectionsOutbox) {
        this.csvObservationParser = csvObservationParser;
        this.shipmentQueryContract = shipmentQueryContract;
        this.commandIdempotencyService = commandIdempotencyService;
        this.importBatchRepository = importBatchRepository;
        this.observationStreamRepository = observationStreamRepository;
        this.observationsInspectionsOutbox = observationsInspectionsOutbox;
    }

    public CommandIdempotencyService.ExecutionResult<ObservationImportView> importCsvObservations(
            UUID tenantId,
            UUID actorId,
            UUID shipmentId,
            String idempotencyKey,
            byte[] fileContent) {
        requireTenantAndActor(tenantId, actorId);
        requireShipment(tenantId, shipmentId);
        if (fileContent == null || fileContent.length == 0) {
            throw new IllegalArgumentException("Observation CSV file is required");
        }

        CsvFileChecksum checksum = CsvFileChecksum.of(sha256(fileContent));
        ImportRequestFingerprint fingerprint = new ImportRequestFingerprint(shipmentId, checksum.value(), fileContent.length);
        // CommandIdempotencyService owns the transaction boundary for the import:
        // idempotency claim, batch state, observation appends, outbox rows, and stored response commit atomically.
        return commandIdempotencyService.execute(
                tenantId,
                COMMAND_TYPE,
                idempotencyKey,
                fingerprint,
                ObservationImportView.class,
                () -> executeImport(tenantId, actorId, shipmentId, idempotencyKey, checksum, fileContent));
    }

    private ObservationImportView executeImport(
            UUID tenantId,
            UUID actorId,
            UUID shipmentId,
            String idempotencyKey,
            CsvFileChecksum checksum,
            byte[] fileContent) {
        Instant receivedAt = Instant.now();
        ObservationImportBatch batch = ObservationImportBatch.receive(
                tenantId,
                shipmentId,
                idempotencyKey,
                checksum,
                actorId,
                UUID.randomUUID(),
                receivedAt);

        ParsedCsvObservationFile parsedFile;
        try {
            parsedFile = csvObservationParser.parse(fileContent);
        } catch (IllegalArgumentException exception) {
            batch.reject(Instant.now());
            importBatchRepository.append(batch);
            return ObservationImportView.from(batch);
        }

        batch.startProcessing();
        importBatchRepository.append(batch);

        ObservationStream stream = ObservationStream.forShipment(tenantId, shipmentId);
        Set<ObservationSourceFactKey> knownSourceFacts = new HashSet<>(observationStreamRepository.readExistingSourceFactKeys(
                tenantId,
                shipmentId,
                sourceFactCandidates(tenantId, shipmentId, batch.id(), parsedFile.rows(), receivedAt)));

        for (ParsedCsvObservationRow parsedRow : parsedFile.rows()) {
            ObservationNormalizationResult result = observationNormalizer.normalize(
                    tenantId,
                    shipmentId,
                    batch.id(),
                    parsedRow.rowNumber(),
                    parsedRow.rawContent(),
                    parsedRow.occurredAtRaw(),
                    parsedRow.temperatureCelsiusRaw(),
                    parsedRow.sourceReference(),
                    receivedAt,
                    knownSourceFacts);

            ObservationImportRow importRow = result.importRow();
            batch.recordRow(importRow);
            importBatchRepository.appendRow(importRow);

            Observation observation = result.observation();
            if (observation != null) {
                stream.append(observation, actorId, batch.correlationId(), null);
                observationStreamRepository.append(observation);
            }
            if (result.sourceFactKey() != null && observation != null) {
                knownSourceFacts.add(result.sourceFactKey());
            }
        }

        batch.complete(Instant.now());
        importBatchRepository.append(batch);

        List<DomainEvent> events = new ArrayList<>();
        events.addAll(stream.pullDomainEvents());
        events.addAll(batch.pullDomainEvents());
        observationsInspectionsOutbox.append(events);

        return ObservationImportView.from(batch);
    }

    private Set<ObservationSourceFactKey> sourceFactCandidates(
            UUID tenantId,
            UUID shipmentId,
            UUID batchId,
            List<ParsedCsvObservationRow> parsedRows,
            Instant recordedAt) {
        Set<ObservationSourceFactKey> candidates = new HashSet<>();
        for (ParsedCsvObservationRow parsedRow : parsedRows) {
            ObservationNormalizationResult result = observationNormalizer.normalize(
                    tenantId,
                    shipmentId,
                    batchId,
                    parsedRow.rowNumber(),
                    parsedRow.rawContent(),
                    parsedRow.occurredAtRaw(),
                    parsedRow.temperatureCelsiusRaw(),
                    parsedRow.sourceReference(),
                    recordedAt,
                    Set.of());
            if (result.observation() != null && result.sourceFactKey() != null) {
                candidates.add(result.sourceFactKey());
            }
        }
        return candidates;
    }

    private void requireTenantAndActor(UUID tenantId, UUID actorId) {
        if (tenantId == null) {
            throw new IllegalArgumentException("Tenant ID is required");
        }
        if (actorId == null) {
            throw new IllegalArgumentException("Actor ID is required");
        }
    }

    private void requireShipment(UUID tenantId, UUID shipmentId) {
        if (shipmentId == null || !shipmentQueryContract.exists(tenantId, shipmentId)) {
            throw new NoSuchElementException("Shipment not found");
        }
    }

    private String sha256(byte[] fileContent) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(fileContent);
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    private record ImportRequestFingerprint(UUID shipmentId, String checksum, int fileSizeBytes) {
    }
}
