package com.coldtrack.modules.diagnosis.domain;

import com.coldtrack.shared.contracts.ContractSnapshotTermSnapshot;
import com.coldtrack.shared.contracts.CustodyWindowSnapshot;
import com.coldtrack.shared.contracts.EvidenceManifestItemSnapshot;
import com.coldtrack.shared.contracts.ObservationEvidenceItem;
import com.coldtrack.shared.contracts.QualityAssessmentSnapshot;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public final class DiagnosticInputHasherV2 {

    private static final String CANONICAL_FORMAT_VERSION = "DIAGNOSTIC_INPUT_CANONICAL_V2";

    public DiagnosticInputHash hash(DiagnosticInputV2 input) {
        return DiagnosticInputHash.of(sha256(canonicalRepresentation(input)));
    }

    public String canonicalRepresentation(DiagnosticInputV2 input) {
        DiagnosticInputV2 requiredInput = Objects.requireNonNull(input, "Diagnostic input v2 is required");
        StringBuilder builder = new StringBuilder();
        appendField(builder, "formatVersion", CANONICAL_FORMAT_VERSION);
        appendEvidencePackage(builder, requiredInput);
        appendPolicyVersionSet(builder, requiredInput);
        appendManifest(builder, requiredInput.manifestItems());
        appendShipment(builder, requiredInput);
        appendCustodyWindows(builder, requiredInput.custodyWindows());
        appendContractSnapshot(builder, requiredInput);
        appendObservationEvidence(builder, requiredInput);
        appendQualityAssessment(builder, requiredInput.qualityAssessment());
        return builder.toString();
    }

    private void appendEvidencePackage(StringBuilder builder, DiagnosticInputV2 input) {
        appendField(builder, "evidencePackageId", uuid(input.evidencePackageId()));
        appendField(builder, "tenantId", uuid(input.tenantId()));
        appendField(builder, "shipmentId", uuid(input.shipmentId()));
        appendField(builder, "evidencePackageVersion", integer(input.evidencePackageVersion()));
        appendField(builder, "contractSnapshotId", uuid(input.contractSnapshotId()));
        appendField(builder, "manifestChecksum", input.manifestChecksum());
        appendField(builder, "manifestItemCount", integer(input.manifestItems().size()));
        appendField(builder, "sealedAt", instant(input.sealedAt()));
    }

    private void appendPolicyVersionSet(StringBuilder builder, DiagnosticInputV2 input) {
        appendField(builder, "contractSnapshotVersion", integer(input.policyVersionSet().contractSnapshotVersion()));
        appendField(builder, "qualityPolicyVersion", input.policyVersionSet().qualityPolicyVersion());
        appendField(builder, "evidenceManifestPolicyVersion", input.policyVersionSet().evidenceManifestPolicyVersion());
        appendField(builder, "diagnosisPolicyVersion", input.policyVersionSet().diagnosisPolicyVersion());
    }

    private void appendManifest(StringBuilder builder, List<EvidenceManifestItemSnapshot> manifestItems) {
        List<EvidenceManifestItemSnapshot> orderedItems = manifestItems.stream()
                .sorted(Comparator.comparing(EvidenceManifestItemSnapshot::canonicalKey)
                        .thenComparing(EvidenceManifestItemSnapshot::contentHash)
                        .thenComparing(item -> instant(item.capturedAt())))
                .toList();
        appendField(builder, "sealedManifestReferenceCount", integer(orderedItems.size()));
        for (EvidenceManifestItemSnapshot item : orderedItems) {
            appendField(builder, "manifestSourceModule", item.sourceModule());
            appendField(builder, "manifestReferenceType", item.referenceType());
            appendField(builder, "manifestReferenceId", item.referenceId());
            appendField(builder, "manifestReferenceVersion", item.referenceVersion());
            appendField(builder, "manifestContentHash", item.contentHash());
            appendField(builder, "manifestCapturedAt", instant(item.capturedAt()));
        }
    }

    private void appendShipment(StringBuilder builder, DiagnosticInputV2 input) {
        appendField(builder, "shipmentSnapshotId", uuid(input.shipment().shipmentId()));
        appendField(builder, "shipmentTenantId", uuid(input.shipment().tenantId()));
        appendField(builder, "shipmentReference", input.shipment().shipmentReference());
        appendField(builder, "shipmentStatus", input.shipment().status());
        appendField(builder, "shipmentCreatedAt", instant(input.shipment().createdAt()));
        appendField(builder, "shipmentPlannedPickupAt", instant(input.shipment().plannedPickupAt()));
        appendField(builder, "shipmentPlannedDeliveryAt", instant(input.shipment().plannedDeliveryAt()));
        appendField(builder, "shipmentActualPickupAt", instant(input.shipment().actualPickupAt()));
        appendField(builder, "shipmentActualDeliveryAt", instant(input.shipment().actualDeliveryAt()));
    }

    private void appendCustodyWindows(StringBuilder builder, List<CustodyWindowSnapshot> custodyWindows) {
        List<CustodyWindowSnapshot> orderedWindows = custodyWindows.stream()
                .sorted(Comparator.comparing(CustodyWindowSnapshot::startedAt)
                        .thenComparing(CustodyWindowSnapshot::custodyWindowId))
                .toList();
        appendField(builder, "custodyWindowCount", integer(orderedWindows.size()));
        for (CustodyWindowSnapshot window : orderedWindows) {
            appendField(builder, "custodyWindowId", uuid(window.custodyWindowId()));
            appendField(builder, "custodyShipmentId", uuid(window.shipmentId()));
            appendField(builder, "custodyParticipantId", uuid(window.participantId()));
            appendField(builder, "custodyParticipantRole", window.participantRole());
            appendField(builder, "custodyType", window.custodyType());
            appendField(builder, "custodyStartedAt", instant(window.startedAt()));
            appendField(builder, "custodyEndedAt", instant(window.endedAt()));
        }
    }

    private void appendContractSnapshot(StringBuilder builder, DiagnosticInputV2 input) {
        appendField(builder, "contractSnapshotId", uuid(input.contractSnapshot().snapshotId()));
        appendField(builder, "contractTenantId", uuid(input.contractSnapshot().tenantId()));
        appendField(builder, "contractShipmentId", uuid(input.contractSnapshot().shipmentId()));
        appendField(builder, "contractVersion", integer(input.contractSnapshot().version()));
        appendField(builder, "contractSupersededSnapshotId", uuid(input.contractSnapshot().supersededSnapshotId()));
        appendField(builder, "contractActorId", uuid(input.contractSnapshot().actorId()));
        appendField(builder, "contractCapturedAt", instant(input.contractSnapshot().capturedAt()));

        List<ContractSnapshotTermSnapshot> orderedTerms = input.contractSnapshot().terms().stream()
                .sorted(Comparator.comparing(ContractSnapshotTermSnapshot::termId))
                .toList();
        appendField(builder, "contractTermCount", integer(orderedTerms.size()));
        for (ContractSnapshotTermSnapshot term : orderedTerms) {
            appendField(builder, "contractTermId", uuid(term.termId()));
            appendField(builder, "contractTermSnapshotId", uuid(term.snapshotId()));
            appendField(builder, "contractTermType", term.termType());
            appendField(builder, "contractTermSourceLabel", term.sourceLabel());
            appendField(builder, "contractTermDescription", term.description());
            appendField(builder, "contractMinimumTemperatureCelsius", decimal(term.minimumTemperatureCelsius()));
            appendField(builder, "contractMaximumTemperatureCelsius", decimal(term.maximumTemperatureCelsius()));
            appendField(builder, "contractMaxExcursionDuration", duration(term.maxExcursionDuration()));
            appendField(builder, "contractResponsiblePartyType", term.responsiblePartyType());
            appendField(builder, "contractResponsibleParticipantId", uuid(term.responsibleParticipantId()));
            appendField(builder, "contractHandlingRequirement", term.handlingRequirement());
            appendField(builder, "contractClauseReference", term.clauseReference());
        }
    }

    private void appendObservationEvidence(StringBuilder builder, DiagnosticInputV2 input) {
        appendField(builder, "observationTenantId", uuid(input.observationEvidence().tenantId()));
        appendField(builder, "observationShipmentId", uuid(input.observationEvidence().shipmentId()));

        List<UUID> importBatchIds = input.observationEvidence().importBatchIds().stream()
                .sorted()
                .toList();
        appendField(builder, "observationImportBatchCount", integer(importBatchIds.size()));
        for (UUID importBatchId : importBatchIds) {
            appendField(builder, "observationImportBatchId", uuid(importBatchId));
        }

        List<ObservationEvidenceItem> observations = input.observationEvidence().observations().stream()
                .sorted(Comparator.comparing(ObservationEvidenceItem::occurredAt)
                        .thenComparing(ObservationEvidenceItem::observationId))
                .toList();
        appendField(builder, "observationCount", integer(observations.size()));
        for (ObservationEvidenceItem observation : observations) {
            appendField(builder, "observationId", uuid(observation.observationId()));
            appendField(builder, "observationImportBatchId", uuid(observation.importBatchId()));
            appendField(builder, "observationImportRowId", uuid(observation.importRowId()));
            appendField(builder, "observationType", observation.type());
            appendField(builder, "observationTemperatureCelsius", decimal(observation.temperatureCelsius()));
            appendField(builder, "observationSource", observation.source());
            appendField(builder, "observationSourceReference", observation.sourceReference());
            appendField(builder, "observationOccurredAt", instant(observation.occurredAt()));
            appendField(builder, "observationRecordedAt", instant(observation.recordedAt()));
        }
    }

    private void appendQualityAssessment(StringBuilder builder, QualityAssessmentSnapshot qualityAssessment) {
        appendField(builder, "qualityAssessmentId", uuid(qualityAssessment.assessmentId()));
        appendField(builder, "qualityTenantId", uuid(qualityAssessment.tenantId()));
        appendField(builder, "qualityShipmentId", uuid(qualityAssessment.shipmentId()));
        appendField(builder, "qualitySourceBatchId", uuid(qualityAssessment.sourceBatchId()));
        appendField(builder, "qualityPolicyVersion", qualityAssessment.policyVersion());
        appendField(builder, "qualityConfidenceScore", decimal(qualityAssessment.confidenceScore()));
        appendField(builder, "qualityBaseScore", decimal(qualityAssessment.baseScore()));
        appendField(builder, "qualityGapPenalty", decimal(qualityAssessment.gapPenalty()));
        appendField(builder, "qualityUnorderedPenalty", decimal(qualityAssessment.unorderedPenalty()));
        appendField(builder, "qualityFinalScore", decimal(qualityAssessment.finalScore()));
        appendField(builder, "qualityEvaluatedAt", instant(qualityAssessment.evaluatedAt()));

        List<QualityAssessmentSnapshot.QualityAnomalySnapshot> anomalies = qualityAssessment.anomalies().stream()
                .sorted(Comparator.comparing(QualityAssessmentSnapshot.QualityAnomalySnapshot::anomalyId))
                .toList();
        appendField(builder, "qualityAnomalyCount", integer(anomalies.size()));
        for (QualityAssessmentSnapshot.QualityAnomalySnapshot anomaly : anomalies) {
            appendField(builder, "qualityAnomalyId", uuid(anomaly.anomalyId()));
            appendField(builder, "qualityAnomalyType", anomaly.anomalyType());
            appendField(builder, "qualityAffectedReferenceType", anomaly.affectedReferenceType());
            appendField(builder, "qualityAffectedReferenceId", anomaly.affectedReferenceId());
            appendField(builder, "qualityAnomalyExplanation", anomaly.explanation());
            appendField(builder, "qualityGapStart", instant(anomaly.gapStart()));
            appendField(builder, "qualityGapEnd", instant(anomaly.gapEnd()));
        }
    }

    private void appendField(StringBuilder builder, String fieldName, String value) {
        builder.append(fieldName.length())
                .append(':')
                .append(fieldName)
                .append('=');
        if (value == null) {
            builder.append('N').append(';');
        } else {
            builder.append('V')
                    .append(value.length())
                    .append(':')
                    .append(value)
                    .append(';');
        }
    }

    private String uuid(UUID value) {
        return value == null ? null : value.toString();
    }

    private String integer(int value) {
        return Integer.toString(value);
    }

    private String decimal(BigDecimal value) {
        return value == null ? null : value.stripTrailingZeros().toPlainString();
    }

    private String instant(Instant value) {
        return value == null ? null : value.toString();
    }

    private String duration(String value) {
        return value == null ? null : Duration.parse(value).toString();
    }

    private String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }
}
