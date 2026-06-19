package com.coldtrack.modules.observationsinspections.domain;

import com.coldtrack.modules.observationsinspections.domain.events.ObservationBatchImported;
import com.coldtrack.shared.events.DomainEvent;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class ObservationImportBatch {

    private final UUID id;
    private final UUID tenantId;
    private final UUID shipmentId;
    private final String idempotencyKey;
    private final CsvFileChecksum checksum;
    private final UUID actorId;
    private final UUID correlationId;
    private final Instant receivedAt;
    private ImportBatchStatus status;
    private Instant completedAt;
    private final List<ObservationImportRow> rows;
    private final List<DomainEvent> domainEvents = new ArrayList<>();

    private ObservationImportBatch(
            UUID id,
            UUID tenantId,
            UUID shipmentId,
            String idempotencyKey,
            CsvFileChecksum checksum,
            ImportBatchStatus status,
            UUID actorId,
            UUID correlationId,
            Instant receivedAt,
            Instant completedAt,
            List<ObservationImportRow> rows) {
        this.id = requireValue(id, "Observation import batch id");
        this.tenantId = requireValue(tenantId, "Tenant id");
        this.shipmentId = requireValue(shipmentId, "Shipment id");
        this.idempotencyKey = requireText(idempotencyKey, "Idempotency key");
        this.checksum = requireValue(checksum, "CSV checksum");
        this.status = requireValue(status, "Import batch status");
        this.actorId = requireValue(actorId, "Actor id");
        this.correlationId = requireValue(correlationId, "Correlation id");
        this.receivedAt = requireValue(receivedAt, "Received timestamp");
        this.completedAt = completedAt;
        this.rows = new ArrayList<>(rows == null ? List.of() : rows);
        validateRows();
        validateTerminalTimestamp();
    }

    public static ObservationImportBatch receive(
            UUID tenantId,
            UUID shipmentId,
            String idempotencyKey,
            CsvFileChecksum checksum,
            UUID actorId,
            UUID correlationId,
            Instant receivedAt) {
        return new ObservationImportBatch(
                UUID.randomUUID(),
                tenantId,
                shipmentId,
                idempotencyKey,
                checksum,
                ImportBatchStatus.RECEIVED,
                actorId,
                correlationId,
                receivedAt,
                null,
                List.of());
    }

    public static ObservationImportBatch rehydrate(
            UUID id,
            UUID tenantId,
            UUID shipmentId,
            String idempotencyKey,
            CsvFileChecksum checksum,
            ImportBatchStatus status,
            UUID actorId,
            UUID correlationId,
            Instant receivedAt,
            Instant completedAt,
            List<ObservationImportRow> rows) {
        return new ObservationImportBatch(
                id,
                tenantId,
                shipmentId,
                idempotencyKey,
                checksum,
                status,
                actorId,
                correlationId,
                receivedAt,
                completedAt,
                rows);
    }

    public void startProcessing() {
        requireMutable();
        if (status != ImportBatchStatus.RECEIVED) {
            throw new IllegalStateException("Only received imports can start processing");
        }
        status = ImportBatchStatus.PROCESSING;
    }

    public void recordRow(ObservationImportRow row) {
        requireMutable();
        if (status != ImportBatchStatus.PROCESSING) {
            throw new IllegalStateException("Rows can only be recorded while import is processing");
        }
        requireBatchRow(row);
        if (rows.stream().anyMatch(existing -> existing.rowNumber().equals(row.rowNumber()))) {
            throw new IllegalArgumentException("Import row number must be unique inside the batch");
        }
        rows.add(row);
    }

    public void complete(Instant completedAt) {
        requireMutable();
        if (status != ImportBatchStatus.PROCESSING) {
            throw new IllegalStateException("Only processing imports can complete");
        }
        this.completedAt = requireValue(completedAt, "Completed timestamp");
        ImportRowCounts counts = rowCounts();
        if (counts.normalized() + counts.rejected() + counts.duplicate() != counts.total()) {
            throw new IllegalStateException("Every preserved row must have a terminal outcome");
        }
        status = ImportBatchStatus.COMPLETED;
        domainEvents.add(ObservationBatchImported.now(
                id,
                tenantId,
                actorId,
                correlationId,
                shipmentId,
                checksum,
                counts,
                completedAt));
    }

    public void reject(Instant rejectedAt) {
        requireMutable();
        if (status != ImportBatchStatus.RECEIVED) {
            throw new IllegalStateException("Only received imports can be structurally rejected");
        }
        this.completedAt = requireValue(rejectedAt, "Rejected timestamp");
        status = ImportBatchStatus.REJECTED;
    }

    public List<DomainEvent> pullDomainEvents() {
        List<DomainEvent> events = List.copyOf(domainEvents);
        domainEvents.clear();
        return events;
    }

    public UUID id() {
        return id;
    }

    public UUID tenantId() {
        return tenantId;
    }

    public UUID shipmentId() {
        return shipmentId;
    }

    public String idempotencyKey() {
        return idempotencyKey;
    }

    public CsvFileChecksum checksum() {
        return checksum;
    }

    public ImportBatchStatus status() {
        return status;
    }

    public UUID actorId() {
        return actorId;
    }

    public UUID correlationId() {
        return correlationId;
    }

    public Instant receivedAt() {
        return receivedAt;
    }

    public Instant completedAt() {
        return completedAt;
    }

    public List<ObservationImportRow> rows() {
        return rows.stream()
                .sorted(Comparator.comparing(row -> row.rowNumber().value()))
                .toList();
    }

    public ImportRowCounts rowCounts() {
        return ImportRowCounts.from(rows);
    }

    private void requireMutable() {
        if (status == ImportBatchStatus.COMPLETED || status == ImportBatchStatus.REJECTED) {
            throw new IllegalStateException("Terminal observation import batches are immutable");
        }
    }

    private void requireBatchRow(ObservationImportRow row) {
        if (row == null) {
            throw new IllegalArgumentException("Import row is required");
        }
        if (!tenantId.equals(row.tenantId()) || !id.equals(row.batchId())) {
            throw new IllegalArgumentException("Import row must belong to the same tenant and batch");
        }
    }

    private void validateRows() {
        Set<ImportRowNumber> seenRows = new HashSet<>();
        for (ObservationImportRow row : rows) {
            requireBatchRow(row);
            if (!seenRows.add(row.rowNumber())) {
                throw new IllegalArgumentException("Import row number must be unique inside the batch");
            }
        }
    }

    private void validateTerminalTimestamp() {
        if ((status == ImportBatchStatus.COMPLETED || status == ImportBatchStatus.REJECTED) && completedAt == null) {
            throw new IllegalArgumentException("Terminal import batches require a completion timestamp");
        }
        if ((status == ImportBatchStatus.RECEIVED || status == ImportBatchStatus.PROCESSING) && completedAt != null) {
            throw new IllegalArgumentException("Non-terminal import batches cannot have a completion timestamp");
        }
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value.trim();
    }

    private static <T> T requireValue(T value, String field) {
        if (value == null) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value;
    }
}
