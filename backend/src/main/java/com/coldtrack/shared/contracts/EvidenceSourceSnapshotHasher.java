package com.coldtrack.shared.contracts;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

public final class EvidenceSourceSnapshotHasher {

    public String hashShipment(ShipmentEvidenceSnapshot shipment) {
        List<String> fields = new ArrayList<>();
        fields.add("ShipmentEvidenceSnapshot");
        fields.add(string(shipment.shipmentId()));
        fields.add(string(shipment.tenantId()));
        fields.add(shipment.shipmentReference());
        fields.add(shipment.status());
        fields.add(string(shipment.createdAt()));
        fields.add(string(shipment.plannedPickupAt()));
        fields.add(string(shipment.plannedDeliveryAt()));
        fields.add(string(shipment.actualPickupAt()));
        fields.add(string(shipment.actualDeliveryAt()));
        shipment.custodyWindows().stream()
                .sorted(Comparator.comparing(CustodyWindowSnapshot::startedAt)
                        .thenComparing(CustodyWindowSnapshot::custodyWindowId))
                .forEach(window -> {
                    fields.add(string(window.custodyWindowId()));
                    fields.add(string(window.participantId()));
                    fields.add(window.participantRole());
                    fields.add(window.custodyType());
                    fields.add(string(window.startedAt()));
                    fields.add(string(window.endedAt()));
                });
        return hash(fields.toArray());
    }

    public String hashCustodyWindow(CustodyWindowSnapshot window) {
        return hash(
                "CustodyWindowSnapshot",
                window.custodyWindowId(),
                window.shipmentId(),
                window.participantId(),
                window.participantRole(),
                window.custodyType(),
                window.startedAt(),
                window.endedAt());
    }

    public String hashContractSnapshot(ContractSnapshotSnapshot snapshot) {
        List<String> fields = new ArrayList<>();
        fields.add("ContractSnapshotSnapshot");
        fields.add(string(snapshot.snapshotId()));
        fields.add(string(snapshot.tenantId()));
        fields.add(string(snapshot.shipmentId()));
        fields.add(Integer.toString(snapshot.version()));
        fields.add(string(snapshot.supersededSnapshotId()));
        snapshot.terms().stream()
                .sorted(Comparator.comparing(ContractSnapshotTermSnapshot::termId))
                .forEach(term -> {
                    fields.add(string(term.termId()));
                    fields.add(term.termType());
                    fields.add(term.sourceLabel());
                    fields.add(term.description());
                    fields.add(decimal(term.minimumTemperatureCelsius()));
                    fields.add(decimal(term.maximumTemperatureCelsius()));
                    fields.add(term.maxExcursionDuration());
                    fields.add(term.responsiblePartyType());
                    fields.add(string(term.responsibleParticipantId()));
                    fields.add(term.handlingRequirement());
                    fields.add(term.clauseReference());
                });
        return hash(fields.toArray());
    }

    public String hashObservationEvidence(ObservationEvidenceSnapshot snapshot) {
        List<String> fields = new ArrayList<>();
        fields.add("ObservationEvidenceSnapshot");
        fields.add(string(snapshot.tenantId()));
        fields.add(string(snapshot.shipmentId()));
        snapshot.importBatchIds().stream().sorted().forEach(id -> fields.add(string(id)));
        snapshot.observations().stream()
                .sorted(Comparator.comparing(ObservationEvidenceItem::occurredAt)
                        .thenComparing(ObservationEvidenceItem::observationId))
                .forEach(observation -> appendObservation(fields, observation));
        return hash(fields.toArray());
    }

    public String hashObservationBatchReference(ObservationEvidenceSnapshot snapshot, UUID batchId) {
        List<String> fields = new ArrayList<>();
        fields.add("ObservationImportBatchReference");
        fields.add(string(snapshot.tenantId()));
        fields.add(string(snapshot.shipmentId()));
        fields.add(string(batchId));
        snapshot.observations().stream()
                .filter(observation -> batchId.equals(observation.importBatchId()))
                .sorted(Comparator.comparing(ObservationEvidenceItem::occurredAt)
                        .thenComparing(ObservationEvidenceItem::observationId))
                .forEach(observation -> appendObservation(fields, observation));
        return hash(fields.toArray());
    }

    public String hashQualityAssessment(QualityAssessmentSnapshot snapshot) {
        List<String> fields = new ArrayList<>();
        fields.add("QualityAssessmentSnapshot");
        fields.add(string(snapshot.assessmentId()));
        fields.add(string(snapshot.tenantId()));
        fields.add(string(snapshot.shipmentId()));
        fields.add(string(snapshot.sourceBatchId()));
        fields.add(snapshot.policyVersion());
        fields.add(decimal(snapshot.confidenceScore()));
        fields.add(decimal(snapshot.baseScore()));
        fields.add(decimal(snapshot.gapPenalty()));
        fields.add(decimal(snapshot.unorderedPenalty()));
        fields.add(decimal(snapshot.finalScore()));
        fields.add(string(snapshot.evaluatedAt()));
        snapshot.anomalies().stream()
                .sorted(Comparator.comparing(QualityAssessmentSnapshot.QualityAnomalySnapshot::anomalyId))
                .forEach(anomaly -> {
                    fields.add(string(anomaly.anomalyId()));
                    fields.add(anomaly.anomalyType());
                    fields.add(anomaly.affectedReferenceType());
                    fields.add(anomaly.affectedReferenceId());
                    fields.add(anomaly.explanation());
                    fields.add(string(anomaly.gapStart()));
                    fields.add(string(anomaly.gapEnd()));
                });
        return hash(fields.toArray());
    }

    public String hashEmptyInspectionSet(UUID tenantId, UUID shipmentId) {
        return hash("EMPTY_INSPECTION_SET", tenantId, shipmentId);
    }

    private void appendObservation(List<String> fields, ObservationEvidenceItem observation) {
        fields.add(string(observation.observationId()));
        fields.add(string(observation.importBatchId()));
        fields.add(string(observation.importRowId()));
        fields.add(observation.type());
        fields.add(decimal(observation.temperatureCelsius()));
        fields.add(observation.source());
        fields.add(observation.sourceReference());
        fields.add(string(observation.occurredAt()));
        fields.add(string(observation.recordedAt()));
    }

    private String hash(Object... values) {
        StringBuilder builder = new StringBuilder();
        for (Object value : values) {
            String text = string(value);
            builder.append(text.length()).append(':').append(text).append(';');
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(builder.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    private String string(Object value) {
        return value == null ? "" : value.toString();
    }

    private String decimal(BigDecimal value) {
        return value == null ? "" : value.stripTrailingZeros().toPlainString();
    }
}
