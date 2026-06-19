package com.coldtrack.modules.diagnosis.application;

import com.coldtrack.shared.contracts.ContractSnapshotSnapshot;
import com.coldtrack.shared.contracts.CustodyWindowSnapshot;
import com.coldtrack.shared.contracts.EvidenceManifestItemSnapshot;
import com.coldtrack.shared.contracts.EvidencePackageSnapshot;
import com.coldtrack.shared.contracts.EvidenceSourceSnapshotHasher;
import com.coldtrack.shared.contracts.ObservationEvidenceSnapshot;
import com.coldtrack.shared.contracts.QualityAssessmentSnapshot;
import com.coldtrack.shared.contracts.ShipmentEvidenceSnapshot;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class SealedManifestVerificationService {

    static final String SHIPMENTCUSTODY = "shipmentcustody";
    static final String CONTRACTSCOMPLIANCE = "contractscompliance";
    static final String OBSERVATIONSINSPECTIONS = "observationsinspections";
    static final String DATAQUALITYTRUST = "dataqualitytrust";
    static final String EVIDENCE = "evidence";

    static final String SHIPMENT_LIFECYCLE = "SHIPMENT_LIFECYCLE";
    static final String CUSTODY_WINDOW = "CUSTODY_WINDOW";
    static final String CONTRACT_SNAPSHOT = "CONTRACT_SNAPSHOT";
    static final String OBSERVATION_SET = "OBSERVATION_SET";
    static final String OBSERVATION_IMPORT_BATCH = "OBSERVATION_IMPORT_BATCH";
    static final String QUALITY_ASSESSMENT = "QUALITY_ASSESSMENT";
    static final String INSPECTION_SET = "INSPECTION_SET";

    private static final String EVIDENCE_MANIFEST_CANONICAL_V1 = "EVIDENCE_MANIFEST_CANONICAL_V1";

    private final EvidenceSourceSnapshotHasher evidenceSourceSnapshotHasher = new EvidenceSourceSnapshotHasher();

    public void verifySealedManifest(EvidencePackageSnapshot evidencePackage) {
        EvidencePackageSnapshot requiredPackage = Objects.requireNonNull(
                evidencePackage,
                "Evidence package snapshot is required");
        List<EvidenceManifestItemSnapshot> manifestItems = canonicalManifestItems(requiredPackage.manifestItems());
        if (manifestItems.isEmpty()) {
            throw new IllegalArgumentException("Sealed manifest requires at least one item");
        }
        if (requiredPackage.manifestItemCount() != manifestItems.size()) {
            throw new IllegalArgumentException("Sealed manifest item count mismatch");
        }
        Set<String> canonicalKeys = new HashSet<>();
        for (EvidenceManifestItemSnapshot item : manifestItems) {
            if (!canonicalKeys.add(item.canonicalKey())) {
                throw new IllegalArgumentException("Sealed manifest contains duplicate reference: " + item.canonicalKey());
            }
        }
        String calculatedChecksum = manifestChecksum(requiredPackage);
        if (!calculatedChecksum.equals(requiredPackage.manifestChecksum())) {
            throw new IllegalArgumentException("Sealed manifest checksum mismatch");
        }
    }

    public void verifyShipment(EvidenceManifestItemSnapshot item, ShipmentEvidenceSnapshot snapshot) {
        verifyReference(
                item,
                SHIPMENTCUSTODY,
                SHIPMENT_LIFECYCLE,
                string(snapshot.shipmentId()),
                null,
                contentHash(snapshot));
    }

    public void verifyCustodyWindow(EvidenceManifestItemSnapshot item, CustodyWindowSnapshot snapshot) {
        verifyReference(
                item,
                SHIPMENTCUSTODY,
                CUSTODY_WINDOW,
                string(snapshot.custodyWindowId()),
                null,
                contentHash(snapshot));
    }

    public void verifyContractSnapshot(EvidenceManifestItemSnapshot item, ContractSnapshotSnapshot snapshot) {
        verifyReference(
                item,
                CONTRACTSCOMPLIANCE,
                CONTRACT_SNAPSHOT,
                string(snapshot.snapshotId()),
                Integer.toString(snapshot.version()),
                contentHash(snapshot));
    }

    public void verifyObservationEvidence(
            EvidenceManifestItemSnapshot item,
            ObservationEvidenceSnapshot snapshot,
            String referenceVersion) {
        verifyReference(
                item,
                OBSERVATIONSINSPECTIONS,
                OBSERVATION_SET,
                string(snapshot.shipmentId()),
                referenceVersion,
                contentHash(snapshot));
    }

    public void verifyObservationBatchReference(
            EvidenceManifestItemSnapshot item,
            ObservationEvidenceSnapshot snapshot,
            UUID batchId) {
        verifyReference(
                item,
                OBSERVATIONSINSPECTIONS,
                OBSERVATION_IMPORT_BATCH,
                string(batchId),
                null,
                contentHash(snapshot, batchId));
    }

    public void verifyQualityAssessment(EvidenceManifestItemSnapshot item, QualityAssessmentSnapshot snapshot) {
        verifyReference(
                item,
                DATAQUALITYTRUST,
                QUALITY_ASSESSMENT,
                string(snapshot.assessmentId()),
                snapshot.policyVersion(),
                contentHash(snapshot));
    }

    public void verifyEmptyInspectionSet(EvidenceManifestItemSnapshot item, UUID tenantId, UUID shipmentId) {
        verifyReference(
                item,
                EVIDENCE,
                INSPECTION_SET,
                "EMPTY_INSPECTION_SET:" + shipmentId,
                "SPRINT_3_EMPTY_INSPECTION_SET",
                emptyInspectionSetHash(tenantId, shipmentId));
    }

    String manifestChecksum(EvidencePackageSnapshot evidencePackage) {
        StringBuilder builder = new StringBuilder();
        appendField(builder, EVIDENCE_MANIFEST_CANONICAL_V1);
        for (EvidenceManifestItemSnapshot item : canonicalManifestItems(evidencePackage.manifestItems())) {
            appendField(builder, item.sourceModule());
            appendField(builder, item.referenceType());
            appendField(builder, item.referenceId());
            appendField(builder, item.referenceVersion() == null ? "" : item.referenceVersion());
            appendField(builder, item.contentHash());
            appendField(builder, item.capturedAt().toString());
        }
        return sha256(builder.toString());
    }

    String contentHash(ShipmentEvidenceSnapshot shipment) {
        return evidenceSourceSnapshotHasher.hashShipment(shipment);
    }

    String contentHash(CustodyWindowSnapshot window) {
        return evidenceSourceSnapshotHasher.hashCustodyWindow(window);
    }

    String contentHash(ContractSnapshotSnapshot snapshot) {
        return evidenceSourceSnapshotHasher.hashContractSnapshot(snapshot);
    }

    String contentHash(ObservationEvidenceSnapshot snapshot) {
        return evidenceSourceSnapshotHasher.hashObservationEvidence(snapshot);
    }

    String contentHash(ObservationEvidenceSnapshot snapshot, UUID batchId) {
        return evidenceSourceSnapshotHasher.hashObservationBatchReference(snapshot, batchId);
    }

    String contentHash(QualityAssessmentSnapshot snapshot) {
        return evidenceSourceSnapshotHasher.hashQualityAssessment(snapshot);
    }

    String emptyInspectionSetHash(UUID tenantId, UUID shipmentId) {
        return evidenceSourceSnapshotHasher.hashEmptyInspectionSet(tenantId, shipmentId);
    }

    private void verifyReference(
            EvidenceManifestItemSnapshot item,
            String sourceModule,
            String referenceType,
            String referenceId,
            String referenceVersion,
            String contentHash) {
        EvidenceManifestItemSnapshot requiredItem = Objects.requireNonNull(item, "Evidence manifest item is required");
        if (!sourceModule.equals(requiredItem.sourceModule())
                || !referenceType.equals(requiredItem.referenceType())
                || !referenceId.equals(requiredItem.referenceId())
                || !string(referenceVersion).equals(string(requiredItem.referenceVersion()))) {
            throw new IllegalArgumentException("Loaded source snapshot does not match sealed manifest reference: "
                    + requiredItem.canonicalKey());
        }
        if (!contentHash.equals(requiredItem.contentHash())) {
            throw new IllegalArgumentException("Sealed manifest content hash mismatch for "
                    + requiredItem.canonicalKey());
        }
    }

    private List<EvidenceManifestItemSnapshot> canonicalManifestItems(
            List<EvidenceManifestItemSnapshot> manifestItems) {
        return List.copyOf(manifestItems == null ? List.of() : manifestItems).stream()
                .map(item -> Objects.requireNonNull(item, "Evidence manifest item is required"))
                .sorted(Comparator.comparing(EvidenceManifestItemSnapshot::canonicalKey)
                        .thenComparing(EvidenceManifestItemSnapshot::contentHash)
                        .thenComparing(item -> item.capturedAt().toString()))
                .toList();
    }

    private void appendField(StringBuilder builder, String value) {
        builder.append(value.length()).append(':').append(value).append(';');
    }

    private String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    private String string(Object value) {
        return value == null ? "" : value.toString();
    }

}
