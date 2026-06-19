package com.coldtrack.modules.evidence.application;

import com.coldtrack.modules.evidence.domain.EvidenceContentHash;
import com.coldtrack.modules.evidence.domain.EvidenceManifestItem;
import com.coldtrack.modules.evidence.domain.EvidenceManifestPolicyVersion;
import com.coldtrack.modules.evidence.domain.EvidenceOutbox;
import com.coldtrack.modules.evidence.domain.EvidencePackage;
import com.coldtrack.modules.evidence.domain.EvidencePackageRepository;
import com.coldtrack.modules.evidence.domain.EvidencePackageVersion;
import com.coldtrack.modules.evidence.domain.EvidenceReferenceId;
import com.coldtrack.modules.evidence.domain.EvidenceReferenceType;
import com.coldtrack.modules.evidence.domain.EvidenceReferenceVersion;
import com.coldtrack.modules.evidence.domain.EvidenceSourceModule;
import com.coldtrack.shared.contracts.ContractSnapshotSnapshot;
import com.coldtrack.shared.contracts.ContractSnapshotQueryContract;
import com.coldtrack.shared.contracts.CustodyWindowSnapshot;
import com.coldtrack.shared.contracts.EvidenceSourceSnapshotHasher;
import com.coldtrack.shared.contracts.ObservationEvidenceItem;
import com.coldtrack.shared.contracts.ObservationEvidenceQueryContract;
import com.coldtrack.shared.contracts.ObservationEvidenceSnapshot;
import com.coldtrack.shared.contracts.PolicyVersionSet;
import com.coldtrack.shared.contracts.QualityAssessmentQueryContract;
import com.coldtrack.shared.contracts.QualityAssessmentSnapshot;
import com.coldtrack.shared.contracts.ShipmentEvidenceQueryContract;
import com.coldtrack.shared.contracts.ShipmentEvidenceSnapshot;
import com.coldtrack.shared.events.DomainEvent;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CreateEvidencePackageService {

    private static final String DEFAULT_DIAGNOSIS_POLICY_VERSION = "DIAGNOSIS_POLICY_V1";

    private final EvidenceSourceSnapshotHasher evidenceSourceSnapshotHasher = new EvidenceSourceSnapshotHasher();
    private final EvidencePackageRepository evidencePackageRepository;
    private final EvidenceOutbox evidenceOutbox;
    private final ShipmentEvidenceQueryContract shipmentEvidenceQueryContract;
    private final ContractSnapshotQueryContract contractSnapshotQueryContract;
    private final ObservationEvidenceQueryContract observationEvidenceQueryContract;
    private final QualityAssessmentQueryContract qualityAssessmentQueryContract;

    public CreateEvidencePackageService(
            EvidencePackageRepository evidencePackageRepository,
            EvidenceOutbox evidenceOutbox,
            ShipmentEvidenceQueryContract shipmentEvidenceQueryContract,
            ContractSnapshotQueryContract contractSnapshotQueryContract,
            ObservationEvidenceQueryContract observationEvidenceQueryContract,
            QualityAssessmentQueryContract qualityAssessmentQueryContract) {
        this.evidencePackageRepository = evidencePackageRepository;
        this.evidenceOutbox = evidenceOutbox;
        this.shipmentEvidenceQueryContract = shipmentEvidenceQueryContract;
        this.contractSnapshotQueryContract = contractSnapshotQueryContract;
        this.observationEvidenceQueryContract = observationEvidenceQueryContract;
        this.qualityAssessmentQueryContract = qualityAssessmentQueryContract;
    }

    @Transactional
    public EvidencePackageView createEvidencePackage(
            UUID tenantId,
            UUID actorId,
            UUID shipmentId,
            UUID contractSnapshotId,
            String diagnosisPolicyVersion,
            Instant fromInclusive,
            Instant toExclusive) {
        if (fromInclusive != null && toExclusive != null && fromInclusive.isAfter(toExclusive)) {
            throw new IllegalArgumentException("Evidence range start cannot be after range end");
        }

        Instant capturedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
        ShipmentEvidenceSnapshot shipment = shipmentEvidenceQueryContract.getShipmentEvidence(tenantId, shipmentId)
                .orElseThrow(() -> new NoSuchElementException("Shipment not found"));
        ContractSnapshotSnapshot contractSnapshot = contractSnapshotQueryContract
                .getContractSnapshot(tenantId, contractSnapshotId)
                .filter(snapshot -> snapshot.shipmentId().equals(shipmentId))
                .orElseThrow(() -> new NoSuchElementException("Contract snapshot not found"));
        ObservationEvidenceSnapshot observations = observationEvidenceQueryContract
                .getObservationEvidence(tenantId, shipmentId, fromInclusive, toExclusive)
                .orElseThrow(() -> new NoSuchElementException("Observation evidence not found"));
        QualityAssessmentSnapshot qualityAssessment = qualityAssessmentQueryContract
                .getLatestCompletedAssessment(tenantId, shipmentId)
                .orElseThrow(() -> new NoSuchElementException("Data quality assessment not found"));

        PolicyVersionSet policyVersionSet = new PolicyVersionSet(
                contractSnapshot.version(),
                qualityAssessment.policyVersion(),
                EvidenceManifestPolicyVersion.EVIDENCE_MANIFEST_POLICY_V1.name(),
                diagnosisPolicyVersion == null || diagnosisPolicyVersion.isBlank()
                        ? DEFAULT_DIAGNOSIS_POLICY_VERSION
                        : diagnosisPolicyVersion.trim());

        EvidencePackage evidencePackage = EvidencePackage.seal(
                tenantId,
                shipmentId,
                nextVersion(tenantId, shipmentId),
                contractSnapshot.snapshotId(),
                policyVersionSet,
                manifestItems(shipment, contractSnapshot, observations, qualityAssessment, capturedAt),
                actorId,
                UUID.randomUUID(),
                capturedAt);

        List<DomainEvent> events = evidencePackage.pullDomainEvents();
        evidencePackageRepository.append(evidencePackage);
        evidenceOutbox.append(events);
        return EvidencePackageView.from(evidencePackage);
    }

    private EvidencePackageVersion nextVersion(UUID tenantId, UUID shipmentId) {
        return evidencePackageRepository.readLatestForShipment(tenantId, shipmentId)
                .map(existing -> existing.version().next())
                .orElse(EvidencePackageVersion.first());
    }

    private List<EvidenceManifestItem> manifestItems(
            ShipmentEvidenceSnapshot shipment,
            ContractSnapshotSnapshot contractSnapshot,
            ObservationEvidenceSnapshot observations,
            QualityAssessmentSnapshot qualityAssessment,
            Instant capturedAt) {
        List<EvidenceManifestItem> items = new ArrayList<>();
        items.add(item(
                EvidenceSourceModule.SHIPMENTCUSTODY,
                EvidenceReferenceType.SHIPMENT_LIFECYCLE,
                shipment.shipmentId().toString(),
                null,
                hashShipment(shipment),
                capturedAt));
        for (CustodyWindowSnapshot custodyWindow : shipment.custodyWindows()) {
            items.add(item(
                    EvidenceSourceModule.SHIPMENTCUSTODY,
                    EvidenceReferenceType.CUSTODY_WINDOW,
                    custodyWindow.custodyWindowId().toString(),
                    null,
                    hashCustodyWindow(custodyWindow),
                    capturedAt));
        }
        items.add(item(
                EvidenceSourceModule.CONTRACTSCOMPLIANCE,
                EvidenceReferenceType.CONTRACT_SNAPSHOT,
                contractSnapshot.snapshotId().toString(),
                Integer.toString(contractSnapshot.version()),
                hashContractSnapshot(contractSnapshot),
                capturedAt));
        items.add(item(
                EvidenceSourceModule.OBSERVATIONSINSPECTIONS,
                EvidenceReferenceType.OBSERVATION_SET,
                observations.shipmentId().toString(),
                observationRangeVersion(observations),
                hashObservationEvidence(observations),
                capturedAt));
        observations.importBatchIds().stream()
                .sorted()
                .forEach(batchId -> items.add(item(
                        EvidenceSourceModule.OBSERVATIONSINSPECTIONS,
                        EvidenceReferenceType.OBSERVATION_IMPORT_BATCH,
                        batchId.toString(),
                        null,
                        hashObservationBatchReference(observations, batchId),
                        capturedAt)));
        items.add(item(
                EvidenceSourceModule.DATAQUALITYTRUST,
                EvidenceReferenceType.QUALITY_ASSESSMENT,
                qualityAssessment.assessmentId().toString(),
                qualityAssessment.policyVersion(),
                hashQualityAssessment(qualityAssessment),
                capturedAt));
        items.add(item(
                EvidenceSourceModule.EVIDENCE,
                EvidenceReferenceType.INSPECTION_SET,
                "EMPTY_INSPECTION_SET:" + shipment.shipmentId(),
                "SPRINT_3_EMPTY_INSPECTION_SET",
                EvidenceContentHash.of(evidenceSourceSnapshotHasher.hashEmptyInspectionSet(
                        shipment.tenantId(),
                        shipment.shipmentId())),
                capturedAt));
        return items;
    }

    private EvidenceManifestItem item(
            EvidenceSourceModule sourceModule,
            EvidenceReferenceType referenceType,
            String referenceId,
            String referenceVersion,
            EvidenceContentHash contentHash,
            Instant capturedAt) {
        return EvidenceManifestItem.referenced(
                sourceModule,
                referenceType,
                EvidenceReferenceId.of(referenceId),
                EvidenceReferenceVersion.ofNullable(referenceVersion),
                contentHash,
                capturedAt);
    }

    private String observationRangeVersion(ObservationEvidenceSnapshot observations) {
        if (observations.observations().isEmpty()) {
            return "EMPTY";
        }
        Instant first = observations.observations().stream()
                .map(ObservationEvidenceItem::occurredAt)
                .min(Comparator.naturalOrder())
                .orElseThrow();
        Instant last = observations.observations().stream()
                .map(ObservationEvidenceItem::occurredAt)
                .max(Comparator.naturalOrder())
                .orElseThrow();
        return first + "/" + last;
    }

    private EvidenceContentHash hashShipment(ShipmentEvidenceSnapshot shipment) {
        return EvidenceContentHash.of(evidenceSourceSnapshotHasher.hashShipment(shipment));
    }

    private EvidenceContentHash hashCustodyWindow(CustodyWindowSnapshot window) {
        return EvidenceContentHash.of(evidenceSourceSnapshotHasher.hashCustodyWindow(window));
    }

    private EvidenceContentHash hashContractSnapshot(ContractSnapshotSnapshot snapshot) {
        return EvidenceContentHash.of(evidenceSourceSnapshotHasher.hashContractSnapshot(snapshot));
    }

    private EvidenceContentHash hashObservationEvidence(ObservationEvidenceSnapshot snapshot) {
        return EvidenceContentHash.of(evidenceSourceSnapshotHasher.hashObservationEvidence(snapshot));
    }

    private EvidenceContentHash hashObservationBatchReference(ObservationEvidenceSnapshot snapshot, UUID batchId) {
        return EvidenceContentHash.of(evidenceSourceSnapshotHasher.hashObservationBatchReference(snapshot, batchId));
    }

    private EvidenceContentHash hashQualityAssessment(QualityAssessmentSnapshot snapshot) {
        return EvidenceContentHash.of(evidenceSourceSnapshotHasher.hashQualityAssessment(snapshot));
    }
}
