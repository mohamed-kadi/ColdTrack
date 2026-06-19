package com.coldtrack.modules.diagnosis.domain;

import com.coldtrack.shared.contracts.EvidencePackageSnapshot;
import com.coldtrack.shared.contracts.PolicyVersionSet;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public record DiagnosticInput(
        UUID evidencePackageId,
        UUID tenantId,
        UUID shipmentId,
        int evidencePackageVersion,
        UUID contractSnapshotId,
        PolicyVersionSet policyVersionSet,
        String manifestChecksum,
        int manifestItemCount,
        Instant sealedAt,
        List<DiagnosticEvidenceReference> evidenceReferences) {

    public DiagnosticInput {
        Objects.requireNonNull(evidencePackageId, "Evidence package id is required");
        Objects.requireNonNull(tenantId, "Tenant id is required");
        Objects.requireNonNull(shipmentId, "Shipment id is required");
        if (evidencePackageVersion <= 0) {
            throw new IllegalArgumentException("Evidence package version must be positive");
        }
        Objects.requireNonNull(contractSnapshotId, "Contract snapshot id is required");
        Objects.requireNonNull(policyVersionSet, "Policy version set is required");
        if (manifestChecksum == null || manifestChecksum.isBlank()) {
            throw new IllegalArgumentException("Manifest checksum is required");
        }
        manifestChecksum = manifestChecksum.trim();
        if (manifestItemCount <= 0) {
            throw new IllegalArgumentException("Manifest item count must be positive");
        }
        Objects.requireNonNull(sealedAt, "Evidence package sealed timestamp is required");
        evidenceReferences = canonicalReferences(evidenceReferences);
        if (evidenceReferences.size() != manifestItemCount) {
            throw new IllegalArgumentException("Manifest item count must match diagnostic evidence references");
        }
    }

    public static DiagnosticInput from(EvidencePackageSnapshot evidencePackage) {
        EvidencePackageSnapshot snapshot = Objects.requireNonNull(evidencePackage, "Evidence package snapshot is required");
        return new DiagnosticInput(
                snapshot.packageId(),
                snapshot.tenantId(),
                snapshot.shipmentId(),
                snapshot.version(),
                snapshot.contractSnapshotId(),
                snapshot.policyVersionSet(),
                snapshot.manifestChecksum(),
                snapshot.manifestItemCount(),
                snapshot.sealedAt(),
                snapshot.manifestItems().stream()
                        .map(DiagnosticEvidenceReference::from)
                        .toList());
    }

    public DiagnosisPolicyVersion diagnosisPolicyVersion() {
        return DiagnosisPolicyVersion.from(policyVersionSet.diagnosisPolicyVersion());
    }

    public DiagnosticEvidenceReference packageReference() {
        return DiagnosticEvidenceReference.evidencePackage(
                evidencePackageId,
                evidencePackageVersion,
                manifestChecksum);
    }

    public List<DiagnosticEvidenceReference> referencesOfType(String referenceType) {
        return evidenceReferences.stream()
                .filter(reference -> reference.referenceType().equals(referenceType))
                .toList();
    }

    private static List<DiagnosticEvidenceReference> canonicalReferences(
            List<DiagnosticEvidenceReference> evidenceReferences) {
        return List.copyOf(evidenceReferences == null ? List.of() : evidenceReferences).stream()
                .map(reference -> Objects.requireNonNull(reference, "Diagnostic evidence reference is required"))
                .sorted(Comparator.comparing(DiagnosticEvidenceReference::sourceModule)
                        .thenComparing(DiagnosticEvidenceReference::referenceType)
                        .thenComparing(reference -> reference.referenceVersion() == null ? "" : reference.referenceVersion())
                        .thenComparing(DiagnosticEvidenceReference::referenceId)
                        .thenComparing(DiagnosticEvidenceReference::contentHash))
                .toList();
    }
}
