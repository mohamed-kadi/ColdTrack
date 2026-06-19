package com.coldtrack.modules.diagnosis.application;

import com.coldtrack.modules.diagnosis.domain.DiagnosisPolicyVersion;
import com.coldtrack.modules.diagnosis.domain.DiagnosticInputV2;
import com.coldtrack.shared.contracts.ContractSnapshotQueryContract;
import com.coldtrack.shared.contracts.ContractSnapshotSnapshot;
import com.coldtrack.shared.contracts.CustodyWindowSnapshot;
import com.coldtrack.shared.contracts.EvidenceManifestItemSnapshot;
import com.coldtrack.shared.contracts.EvidencePackageSnapshot;
import com.coldtrack.shared.contracts.ObservationEvidenceQueryContract;
import com.coldtrack.shared.contracts.ObservationEvidenceSnapshot;
import com.coldtrack.shared.contracts.QualityAssessmentQueryContract;
import com.coldtrack.shared.contracts.QualityAssessmentSnapshot;
import com.coldtrack.shared.contracts.ShipmentEvidenceQueryContract;
import com.coldtrack.shared.contracts.ShipmentEvidenceSnapshot;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

@Service
public class DiagnosticInputV2Assembler {

    private final ShipmentEvidenceQueryContract shipmentEvidenceQueryContract;
    private final ContractSnapshotQueryContract contractSnapshotQueryContract;
    private final ObservationEvidenceQueryContract observationEvidenceQueryContract;
    private final QualityAssessmentQueryContract qualityAssessmentQueryContract;
    private final SealedManifestVerificationService sealedManifestVerificationService;

    public DiagnosticInputV2Assembler(
            ShipmentEvidenceQueryContract shipmentEvidenceQueryContract,
            ContractSnapshotQueryContract contractSnapshotQueryContract,
            ObservationEvidenceQueryContract observationEvidenceQueryContract,
            QualityAssessmentQueryContract qualityAssessmentQueryContract,
            SealedManifestVerificationService sealedManifestVerificationService) {
        this.shipmentEvidenceQueryContract = shipmentEvidenceQueryContract;
        this.contractSnapshotQueryContract = contractSnapshotQueryContract;
        this.observationEvidenceQueryContract = observationEvidenceQueryContract;
        this.qualityAssessmentQueryContract = qualityAssessmentQueryContract;
        this.sealedManifestVerificationService = sealedManifestVerificationService;
    }

    public DiagnosticInputV2 assemble(EvidencePackageSnapshot evidencePackage) {
        EvidencePackageSnapshot requiredPackage = Objects.requireNonNull(
                evidencePackage,
                "Evidence package snapshot is required");
        if (DiagnosisPolicyVersion.from(requiredPackage.policyVersionSet().diagnosisPolicyVersion())
                != DiagnosisPolicyVersion.DIAGNOSIS_POLICY_V2) {
            throw new IllegalArgumentException("DiagnosticInputV2 assembly requires DIAGNOSIS_POLICY_V2");
        }

        sealedManifestVerificationService.verifySealedManifest(requiredPackage);
        ManifestIndex manifest = ManifestIndex.from(requiredPackage);

        ShipmentEvidenceSnapshot shipment = loadShipment(requiredPackage, manifest);
        List<CustodyWindowSnapshot> custodyWindows = verifyCustodyWindows(manifest, shipment);
        ContractSnapshotSnapshot contractSnapshot = loadContractSnapshot(requiredPackage, manifest);
        ObservationEvidenceSnapshot observationEvidence = loadObservationEvidence(requiredPackage, manifest);
        verifyObservationBatchReferences(manifest, observationEvidence);
        QualityAssessmentSnapshot qualityAssessment = loadQualityAssessment(requiredPackage, manifest);
        verifySyntheticEvidence(requiredPackage, manifest);

        return DiagnosticInputV2.from(
                requiredPackage,
                shipment,
                contractSnapshot,
                observationEvidence,
                qualityAssessment,
                custodyWindows);
    }

    private ShipmentEvidenceSnapshot loadShipment(EvidencePackageSnapshot evidencePackage, ManifestIndex manifest) {
        EvidenceManifestItemSnapshot item = manifest.requiredSingle(
                SealedManifestVerificationService.SHIPMENTCUSTODY,
                SealedManifestVerificationService.SHIPMENT_LIFECYCLE);
        UUID shipmentId = uuid(item.referenceId(), "Shipment lifecycle manifest reference id");
        if (!evidencePackage.shipmentId().equals(shipmentId)) {
            throw new IllegalArgumentException("Shipment lifecycle manifest reference does not match evidence package");
        }

        ShipmentEvidenceSnapshot snapshot = shipmentEvidenceQueryContract
                .getShipmentEvidence(evidencePackage.tenantId(), shipmentId)
                .orElseThrow(() -> new NoSuchElementException("Shipment evidence snapshot not found"));
        requireSameTenantAndShipment(evidencePackage, snapshot.tenantId(), snapshot.shipmentId(), "Shipment evidence");
        sealedManifestVerificationService.verifyShipment(item, snapshot);
        return snapshot;
    }

    private List<CustodyWindowSnapshot> verifyCustodyWindows(ManifestIndex manifest, ShipmentEvidenceSnapshot shipment) {
        Map<UUID, CustodyWindowSnapshot> custodyWindowsById = shipment.custodyWindows().stream()
                .collect(Collectors.toMap(CustodyWindowSnapshot::custodyWindowId, Function.identity()));
        return manifest.requiredAtLeastOne(
                        SealedManifestVerificationService.SHIPMENTCUSTODY,
                        SealedManifestVerificationService.CUSTODY_WINDOW)
                .stream()
                .map(item -> {
                    UUID custodyWindowId = uuid(item.referenceId(), "Custody-window manifest reference id");
                    CustodyWindowSnapshot custodyWindow = custodyWindowsById.get(custodyWindowId);
                    if (custodyWindow == null) {
                        throw new NoSuchElementException("Custody-window evidence snapshot not found");
                    }
                    sealedManifestVerificationService.verifyCustodyWindow(item, custodyWindow);
                    return custodyWindow;
                })
                .sorted(Comparator.comparing(CustodyWindowSnapshot::startedAt)
                        .thenComparing(CustodyWindowSnapshot::custodyWindowId))
                .toList();
    }

    private ContractSnapshotSnapshot loadContractSnapshot(
            EvidencePackageSnapshot evidencePackage,
            ManifestIndex manifest) {
        EvidenceManifestItemSnapshot item = manifest.requiredSingle(
                SealedManifestVerificationService.CONTRACTSCOMPLIANCE,
                SealedManifestVerificationService.CONTRACT_SNAPSHOT);
        UUID snapshotId = uuid(item.referenceId(), "Contract-snapshot manifest reference id");
        if (!evidencePackage.contractSnapshotId().equals(snapshotId)) {
            throw new IllegalArgumentException("Contract-snapshot manifest reference does not match evidence package");
        }

        ContractSnapshotSnapshot snapshot = contractSnapshotQueryContract
                .getContractSnapshot(evidencePackage.tenantId(), snapshotId)
                .orElseThrow(() -> new NoSuchElementException("Contract snapshot not found"));
        requireSameTenantAndShipment(evidencePackage, snapshot.tenantId(), snapshot.shipmentId(), "Contract snapshot");
        sealedManifestVerificationService.verifyContractSnapshot(item, snapshot);
        return snapshot;
    }

    private ObservationEvidenceSnapshot loadObservationEvidence(
            EvidencePackageSnapshot evidencePackage,
            ManifestIndex manifest) {
        EvidenceManifestItemSnapshot item = manifest.requiredSingle(
                SealedManifestVerificationService.OBSERVATIONSINSPECTIONS,
                SealedManifestVerificationService.OBSERVATION_SET);
        if (!evidencePackage.shipmentId().toString().equals(item.referenceId())) {
            throw new IllegalArgumentException("Observation-set manifest reference does not match evidence package");
        }

        ObservationRange range = ObservationRange.from(item.referenceVersion());
        ObservationEvidenceSnapshot snapshot = observationEvidenceQueryContract
                .getObservationEvidence(evidencePackage.tenantId(), evidencePackage.shipmentId(), range.from(), range.to())
                .orElseThrow(() -> new NoSuchElementException("Observation evidence snapshot not found"));
        requireSameTenantAndShipment(evidencePackage, snapshot.tenantId(), snapshot.shipmentId(), "Observation evidence");
        sealedManifestVerificationService.verifyObservationEvidence(item, snapshot, item.referenceVersion());
        return snapshot;
    }

    private void verifyObservationBatchReferences(ManifestIndex manifest, ObservationEvidenceSnapshot observationEvidence) {
        for (EvidenceManifestItemSnapshot item : manifest.items(
                SealedManifestVerificationService.OBSERVATIONSINSPECTIONS,
                SealedManifestVerificationService.OBSERVATION_IMPORT_BATCH)) {
            UUID batchId = uuid(item.referenceId(), "Observation import-batch manifest reference id");
            if (!observationEvidence.importBatchIds().contains(batchId)) {
                throw new NoSuchElementException("Observation import-batch evidence snapshot not found");
            }
            sealedManifestVerificationService.verifyObservationBatchReference(item, observationEvidence, batchId);
        }
    }

    private QualityAssessmentSnapshot loadQualityAssessment(
            EvidencePackageSnapshot evidencePackage,
            ManifestIndex manifest) {
        EvidenceManifestItemSnapshot item = manifest.requiredSingle(
                SealedManifestVerificationService.DATAQUALITYTRUST,
                SealedManifestVerificationService.QUALITY_ASSESSMENT);
        UUID assessmentId = uuid(item.referenceId(), "Quality-assessment manifest reference id");
        QualityAssessmentSnapshot snapshot = qualityAssessmentQueryContract
                .getAssessment(evidencePackage.tenantId(), assessmentId)
                .orElseThrow(() -> new NoSuchElementException("Quality assessment snapshot not found"));
        requireSameTenantAndShipment(evidencePackage, snapshot.tenantId(), snapshot.shipmentId(), "Quality assessment");
        sealedManifestVerificationService.verifyQualityAssessment(item, snapshot);
        return snapshot;
    }

    private void verifySyntheticEvidence(EvidencePackageSnapshot evidencePackage, ManifestIndex manifest) {
        for (EvidenceManifestItemSnapshot item : manifest.items(
                SealedManifestVerificationService.EVIDENCE,
                SealedManifestVerificationService.INSPECTION_SET)) {
            sealedManifestVerificationService.verifyEmptyInspectionSet(
                    item,
                    evidencePackage.tenantId(),
                    evidencePackage.shipmentId());
        }
    }

    private void requireSameTenantAndShipment(
            EvidencePackageSnapshot evidencePackage,
            UUID tenantId,
            UUID shipmentId,
            String sourceName) {
        if (!evidencePackage.tenantId().equals(tenantId) || !evidencePackage.shipmentId().equals(shipmentId)) {
            throw new IllegalArgumentException(sourceName + " does not match evidence package tenant and shipment");
        }
    }

    private UUID uuid(String value, String fieldName) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException(fieldName + " must be a UUID", exception);
        }
    }

    private record ObservationRange(Instant from, Instant to) {

        static ObservationRange from(String referenceVersion) {
            if (referenceVersion == null || referenceVersion.isBlank() || "EMPTY".equals(referenceVersion)) {
                throw new IllegalArgumentException("Observation-set manifest reference version must contain a sealed range");
            }
            String[] parts = referenceVersion.split("/", -1);
            if (parts.length != 2 || parts[0].isBlank() || parts[1].isBlank()) {
                throw new IllegalArgumentException("Observation-set manifest reference version must contain a sealed range");
            }
            return new ObservationRange(Instant.parse(parts[0]), Instant.parse(parts[1]));
        }
    }

    private record ManifestIndex(List<EvidenceManifestItemSnapshot> manifestItems) {

        static ManifestIndex from(EvidencePackageSnapshot evidencePackage) {
            return new ManifestIndex(List.copyOf(evidencePackage.manifestItems()).stream()
                    .sorted(Comparator.comparing(EvidenceManifestItemSnapshot::canonicalKey)
                            .thenComparing(EvidenceManifestItemSnapshot::contentHash)
                            .thenComparing(item -> item.capturedAt().toString()))
                    .toList());
        }

        EvidenceManifestItemSnapshot requiredSingle(String sourceModule, String referenceType) {
            List<EvidenceManifestItemSnapshot> matches = items(sourceModule, referenceType);
            if (matches.isEmpty()) {
                throw new IllegalArgumentException("Sealed manifest is missing " + sourceModule + " " + referenceType);
            }
            if (matches.size() > 1) {
                throw new IllegalArgumentException("Sealed manifest has multiple " + sourceModule + " " + referenceType
                        + " references");
            }
            return matches.get(0);
        }

        List<EvidenceManifestItemSnapshot> requiredAtLeastOne(String sourceModule, String referenceType) {
            List<EvidenceManifestItemSnapshot> matches = items(sourceModule, referenceType);
            if (matches.isEmpty()) {
                throw new IllegalArgumentException("Sealed manifest is missing " + sourceModule + " " + referenceType);
            }
            return matches;
        }

        List<EvidenceManifestItemSnapshot> items(String sourceModule, String referenceType) {
            return manifestItems.stream()
                    .filter(item -> sourceModule.equals(item.sourceModule()))
                    .filter(item -> referenceType.equals(item.referenceType()))
                    .toList();
        }
    }
}
