package com.coldtrack.modules.diagnosis.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.coldtrack.shared.contracts.EvidenceManifestItemSnapshot;
import com.coldtrack.shared.contracts.EvidencePackageSnapshot;
import com.coldtrack.shared.contracts.PolicyVersionSet;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DiagnosticInputHasherTest {

    private static final UUID PACKAGE_ID = UUID.fromString("00000000-0000-0000-0000-000000000101");
    private static final UUID TENANT_ID = UUID.fromString("00000000-0000-0000-0000-000000000102");
    private static final UUID SHIPMENT_ID = UUID.fromString("00000000-0000-0000-0000-000000000103");
    private static final UUID CONTRACT_SNAPSHOT_ID = UUID.fromString("00000000-0000-0000-0000-000000000104");
    private static final Instant SEALED_AT = Instant.parse("2026-06-01T12:00:00Z");
    private static final Instant CAPTURED_AT = Instant.parse("2026-06-01T12:00:01Z");
    private static final PolicyVersionSet POLICY_VERSION_SET = new PolicyVersionSet(
            7,
            "QUALITY_POLICY_V1",
            "EVIDENCE_MANIFEST_POLICY_V1",
            "DIAGNOSIS_POLICY_V1");
    private static final String MANIFEST_CHECKSUM =
            "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";

    private final DiagnosticInputHasher hasher = new DiagnosticInputHasher();

    @Test
    void diagnosticInputHashUsesDeterministicCanonicalOrdering() {
        String representation = hasher.canonicalRepresentation(snapshot(List.of(
                qualityItem(),
                observationItem(),
                contractItem(),
                custodyItem())));

        assertThat(representation.indexOf("contractscompliance")).isLessThan(representation.indexOf("dataqualitytrust"));
        assertThat(representation.indexOf("dataqualitytrust")).isLessThan(representation.indexOf("observationsinspections"));
        assertThat(representation.indexOf("observationsinspections")).isLessThan(representation.indexOf("shipmentcustody"));
    }

    @Test
    void diagnosticInputHashIsIndependentOfDatabaseRowOrdering() {
        DiagnosticInputHash canonical = hasher.hash(snapshot(List.of(contractItem(), qualityItem(), observationItem(), custodyItem())));
        DiagnosticInputHash databaseReloadedInReverseOrder =
                hasher.hash(snapshot(List.of(custodyItem(), observationItem(), qualityItem(), contractItem())));

        assertThat(databaseReloadedInReverseOrder).isEqualTo(canonical);
    }

    @Test
    void diagnosticInputHashIsIndependentOfJvmObjectOrdering() {
        Set<EvidenceManifestItemSnapshot> unorderedSet = new HashSet<>(List.of(
                observationItem(),
                custodyItem(),
                contractItem(),
                qualityItem()));
        List<EvidenceManifestItemSnapshot> jvmOrderedItems = new ArrayList<>(unorderedSet);

        assertThat(hasher.hash(snapshot(jvmOrderedItems)))
                .isEqualTo(hasher.hash(snapshot(List.of(contractItem(), qualityItem(), observationItem(), custodyItem()))));
    }

    @Test
    void sameEvidencePackageSnapshotProducesIdenticalHashAcrossRepeatedRuns() {
        EvidencePackageSnapshot snapshot = snapshot(List.of(contractItem(), qualityItem(), observationItem(), custodyItem()));

        DiagnosticInputHash first = hasher.hash(snapshot);
        DiagnosticInputHash second = hasher.hash(snapshot);
        DiagnosticInputHash third = hasher.hash(snapshot);

        assertThat(List.of(first, second, third)).containsOnly(first);
    }

    @Test
    void sameEvidencePackageSnapshotProducesIdenticalHashAfterSimulatedApplicationRestart() {
        EvidencePackageSnapshot snapshot = snapshot(List.of(contractItem(), qualityItem(), observationItem(), custodyItem()));

        DiagnosticInputHash beforeRestart = new DiagnosticInputHasher().hash(snapshot);
        DiagnosticInputHash afterRestart = new DiagnosticInputHasher().hash(snapshot);

        assertThat(afterRestart).isEqualTo(beforeRestart);
    }

    @Test
    void sameEvidencePackageSnapshotProducesIdenticalHashAfterRepositoryReload() {
        EvidencePackageSnapshot originallyLoaded = snapshot(List.of(contractItem(), qualityItem(), observationItem(), custodyItem()));
        EvidencePackageSnapshot reloadedFromRepository = new EvidencePackageSnapshot(
                originallyLoaded.packageId(),
                originallyLoaded.tenantId(),
                originallyLoaded.shipmentId(),
                originallyLoaded.version(),
                originallyLoaded.contractSnapshotId(),
                originallyLoaded.policyVersionSet(),
                originallyLoaded.manifestChecksum(),
                originallyLoaded.manifestItemCount(),
                originallyLoaded.sealedAt(),
                List.of(custodyItem(), observationItem(), qualityItem(), contractItem()));

        assertThat(hasher.hash(reloadedFromRepository)).isEqualTo(hasher.hash(originallyLoaded));
    }

    static EvidencePackageSnapshot snapshot(List<EvidenceManifestItemSnapshot> items) {
        return new EvidencePackageSnapshot(
                PACKAGE_ID,
                TENANT_ID,
                SHIPMENT_ID,
                3,
                CONTRACT_SNAPSHOT_ID,
                POLICY_VERSION_SET,
                MANIFEST_CHECKSUM,
                items.size(),
                SEALED_AT,
                items);
    }

    static EvidenceManifestItemSnapshot contractItem() {
        return item(
                "00000000-0000-0000-0000-000000000201",
                1,
                "contractscompliance",
                "CONTRACT_SNAPSHOT",
                CONTRACT_SNAPSHOT_ID.toString(),
                "7",
                "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb");
    }

    static EvidenceManifestItemSnapshot qualityItem() {
        return item(
                "00000000-0000-0000-0000-000000000202",
                2,
                "dataqualitytrust",
                "QUALITY_ASSESSMENT",
                "00000000-0000-0000-0000-000000000301",
                "QUALITY_POLICY_V1",
                "cccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccc");
    }

    static EvidenceManifestItemSnapshot observationItem() {
        return item(
                "00000000-0000-0000-0000-000000000203",
                3,
                "observationsinspections",
                "OBSERVATION_SET",
                SHIPMENT_ID.toString(),
                "2026-06-01T00:00:00Z/2026-06-01T12:00:00Z",
                "dddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddd");
    }

    static EvidenceManifestItemSnapshot custodyItem() {
        return item(
                "00000000-0000-0000-0000-000000000204",
                4,
                "shipmentcustody",
                "CUSTODY_WINDOW",
                "00000000-0000-0000-0000-000000000401",
                null,
                "eeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeee");
    }

    private static EvidenceManifestItemSnapshot item(
            String manifestItemId,
            int canonicalOrder,
            String sourceModule,
            String referenceType,
            String referenceId,
            String referenceVersion,
            String contentHash) {
        return new EvidenceManifestItemSnapshot(
                UUID.fromString(manifestItemId),
                PACKAGE_ID,
                canonicalOrder,
                sourceModule + "|" + referenceType + "|" + referenceId + "|" + (referenceVersion == null ? "" : referenceVersion),
                sourceModule,
                referenceType,
                referenceId,
                referenceVersion,
                contentHash,
                CAPTURED_AT);
    }
}
