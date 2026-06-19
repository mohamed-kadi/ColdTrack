package com.coldtrack.modules.diagnosis.domain;

import com.coldtrack.shared.contracts.ContractSnapshotSnapshot;
import com.coldtrack.shared.contracts.ContractSnapshotTermSnapshot;
import com.coldtrack.shared.contracts.CustodyWindowSnapshot;
import com.coldtrack.shared.contracts.EvidenceManifestItemSnapshot;
import com.coldtrack.shared.contracts.EvidencePackageSnapshot;
import com.coldtrack.shared.contracts.ObservationEvidenceSnapshot;
import com.coldtrack.shared.contracts.PolicyVersionSet;
import com.coldtrack.shared.contracts.QualityAssessmentSnapshot;
import com.coldtrack.shared.contracts.ShipmentEvidenceSnapshot;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public record DiagnosticInputV2(
        UUID evidencePackageId,
        UUID tenantId,
        UUID shipmentId,
        int evidencePackageVersion,
        UUID contractSnapshotId,
        PolicyVersionSet policyVersionSet,
        String manifestChecksum,
        Instant sealedAt,
        List<EvidenceManifestItemSnapshot> manifestItems,
        ShipmentEvidenceSnapshot shipment,
        ContractSnapshotSnapshot contractSnapshot,
        ObservationEvidenceSnapshot observationEvidence,
        QualityAssessmentSnapshot qualityAssessment,
        List<CustodyWindowSnapshot> custodyWindows,
        List<ContractSnapshotTermSnapshot> contractResponsiblePartyRules) {

    public DiagnosticInputV2 {
        Objects.requireNonNull(evidencePackageId, "Evidence package id is required");
        Objects.requireNonNull(tenantId, "Tenant id is required");
        Objects.requireNonNull(shipmentId, "Shipment id is required");
        if (evidencePackageVersion <= 0) {
            throw new IllegalArgumentException("Evidence package version must be positive");
        }
        Objects.requireNonNull(contractSnapshotId, "Contract snapshot id is required");
        Objects.requireNonNull(policyVersionSet, "Policy version set is required");
        if (DiagnosisPolicyVersion.from(policyVersionSet.diagnosisPolicyVersion())
                != DiagnosisPolicyVersion.DIAGNOSIS_POLICY_V2) {
            throw new IllegalArgumentException("DiagnosticInputV2 requires DIAGNOSIS_POLICY_V2");
        }
        if (manifestChecksum == null || manifestChecksum.isBlank()) {
            throw new IllegalArgumentException("Manifest checksum is required");
        }
        manifestChecksum = manifestChecksum.trim();
        Objects.requireNonNull(sealedAt, "Evidence package sealed timestamp is required");
        manifestItems = canonicalManifestItems(manifestItems);
        if (manifestItems.isEmpty()) {
            throw new IllegalArgumentException("DiagnosticInputV2 requires sealed manifest references");
        }
        shipment = Objects.requireNonNull(shipment, "Shipment evidence snapshot is required");
        contractSnapshot = Objects.requireNonNull(contractSnapshot, "Contract snapshot is required");
        observationEvidence = Objects.requireNonNull(observationEvidence, "Observation evidence snapshot is required");
        qualityAssessment = Objects.requireNonNull(qualityAssessment, "Quality assessment snapshot is required");
        custodyWindows = canonicalCustodyWindows(custodyWindows);
        contractResponsiblePartyRules = canonicalResponsiblePartyRules(contractResponsiblePartyRules);
    }

    public static DiagnosticInputV2 from(
            EvidencePackageSnapshot evidencePackage,
            ShipmentEvidenceSnapshot shipment,
            ContractSnapshotSnapshot contractSnapshot,
            ObservationEvidenceSnapshot observationEvidence,
            QualityAssessmentSnapshot qualityAssessment,
            List<CustodyWindowSnapshot> custodyWindows) {
        EvidencePackageSnapshot requiredPackage = Objects.requireNonNull(
                evidencePackage,
                "Evidence package snapshot is required");
        ContractSnapshotSnapshot requiredContract = Objects.requireNonNull(
                contractSnapshot,
                "Contract snapshot is required");
        return new DiagnosticInputV2(
                requiredPackage.packageId(),
                requiredPackage.tenantId(),
                requiredPackage.shipmentId(),
                requiredPackage.version(),
                requiredPackage.contractSnapshotId(),
                requiredPackage.policyVersionSet(),
                requiredPackage.manifestChecksum(),
                requiredPackage.sealedAt(),
                requiredPackage.manifestItems(),
                shipment,
                requiredContract,
                observationEvidence,
                qualityAssessment,
                custodyWindows,
                requiredContract.terms().stream()
                        .filter(term -> "RESPONSIBLE_PARTY_RULE".equals(term.termType()))
                        .toList());
    }

    private static List<EvidenceManifestItemSnapshot> canonicalManifestItems(
            List<EvidenceManifestItemSnapshot> manifestItems) {
        return List.copyOf(manifestItems == null ? List.of() : manifestItems).stream()
                .map(item -> Objects.requireNonNull(item, "Evidence manifest item is required"))
                .sorted(Comparator.comparing(EvidenceManifestItemSnapshot::canonicalKey)
                        .thenComparing(EvidenceManifestItemSnapshot::contentHash)
                        .thenComparing(item -> item.capturedAt().toString()))
                .toList();
    }

    private static List<CustodyWindowSnapshot> canonicalCustodyWindows(
            List<CustodyWindowSnapshot> custodyWindows) {
        return List.copyOf(custodyWindows == null ? List.of() : custodyWindows).stream()
                .map(window -> Objects.requireNonNull(window, "Custody window snapshot is required"))
                .sorted(Comparator.comparing(CustodyWindowSnapshot::startedAt)
                        .thenComparing(CustodyWindowSnapshot::custodyWindowId))
                .toList();
    }

    private static List<ContractSnapshotTermSnapshot> canonicalResponsiblePartyRules(
            List<ContractSnapshotTermSnapshot> rules) {
        return List.copyOf(rules == null ? List.of() : rules).stream()
                .map(rule -> Objects.requireNonNull(rule, "Responsible-party rule snapshot is required"))
                .sorted(Comparator.comparing(ContractSnapshotTermSnapshot::termId))
                .toList();
    }
}
