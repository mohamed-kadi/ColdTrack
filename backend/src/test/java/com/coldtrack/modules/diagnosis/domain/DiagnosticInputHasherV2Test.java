package com.coldtrack.modules.diagnosis.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.coldtrack.shared.contracts.ContractSnapshotSnapshot;
import com.coldtrack.shared.contracts.ContractSnapshotTermSnapshot;
import com.coldtrack.shared.contracts.CustodyWindowSnapshot;
import com.coldtrack.shared.contracts.EvidenceManifestItemSnapshot;
import com.coldtrack.shared.contracts.ObservationEvidenceItem;
import com.coldtrack.shared.contracts.ObservationEvidenceSnapshot;
import com.coldtrack.shared.contracts.PolicyVersionSet;
import com.coldtrack.shared.contracts.QualityAssessmentSnapshot;
import com.coldtrack.shared.contracts.ShipmentEvidenceSnapshot;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DiagnosticInputHasherV2Test {

    private static final UUID PACKAGE_ID = UUID.fromString("00000000-0000-0000-0000-000000005001");
    private static final UUID TENANT_ID = UUID.fromString("00000000-0000-0000-0000-000000005002");
    private static final UUID SHIPMENT_ID = UUID.fromString("00000000-0000-0000-0000-000000005003");
    private static final UUID CONTRACT_SNAPSHOT_ID = UUID.fromString("00000000-0000-0000-0000-000000005004");
    private static final UUID ACTOR_ID = UUID.fromString("00000000-0000-0000-0000-000000005005");
    private static final UUID SUPPLIER_ID = UUID.fromString("00000000-0000-0000-0000-000000005006");
    private static final UUID CARRIER_ID = UUID.fromString("00000000-0000-0000-0000-000000005007");
    private static final UUID CUSTODY_WINDOW_1_ID = UUID.fromString("00000000-0000-0000-0000-000000005008");
    private static final UUID CUSTODY_WINDOW_2_ID = UUID.fromString("00000000-0000-0000-0000-000000005009");
    private static final UUID IMPORT_BATCH_1_ID = UUID.fromString("00000000-0000-0000-0000-000000005010");
    private static final UUID IMPORT_BATCH_2_ID = UUID.fromString("00000000-0000-0000-0000-000000005011");
    private static final UUID OBSERVATION_1_ID = UUID.fromString("00000000-0000-0000-0000-000000005012");
    private static final UUID OBSERVATION_2_ID = UUID.fromString("00000000-0000-0000-0000-000000005013");
    private static final UUID IMPORT_ROW_1_ID = UUID.fromString("00000000-0000-0000-0000-000000005014");
    private static final UUID IMPORT_ROW_2_ID = UUID.fromString("00000000-0000-0000-0000-000000005015");
    private static final UUID QUALITY_ASSESSMENT_ID = UUID.fromString("00000000-0000-0000-0000-000000005016");
    private static final UUID TERM_1_ID = UUID.fromString("00000000-0000-0000-0000-000000005017");
    private static final UUID TERM_2_ID = UUID.fromString("00000000-0000-0000-0000-000000005018");
    private static final UUID ANOMALY_1_ID = UUID.fromString("00000000-0000-0000-0000-000000005019");
    private static final UUID ANOMALY_2_ID = UUID.fromString("00000000-0000-0000-0000-000000005020");
    private static final Instant SEALED_AT = Instant.parse("2026-06-18T14:00:00Z");
    private static final Instant CAPTURED_AT = Instant.parse("2026-06-18T14:00:01Z");
    private static final Instant OBSERVATION_CAPTURED_AT = Instant.parse("2026-06-18T14:00:02Z");
    private static final Instant OBSERVED_1_AT = Instant.parse("2026-06-18T11:00:00Z");
    private static final Instant OBSERVED_2_AT = Instant.parse("2026-06-18T12:00:00Z");
    private static final String MANIFEST_CHECKSUM =
            "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";

    private final DiagnosticInputHasherV2 hasher = new DiagnosticInputHasherV2();

    @Test
    void hashIsStableAcrossRepeatedRunsInstancesAndInputOrdering() {
        DiagnosticInputV2 canonical = input(false, OBSERVATION_CAPTURED_AT, "PT30M", new BigDecimal("1.000000"));
        DiagnosticInputV2 reordered = input(true, Instant.parse("2026-06-18T16:00:00Z"), "PT1800S", new BigDecimal("1.0"));

        DiagnosticInputHash first = hasher.hash(canonical);
        DiagnosticInputHash second = hasher.hash(canonical);
        DiagnosticInputHash afterRestart = new DiagnosticInputHasherV2().hash(canonical);
        DiagnosticInputHash afterDatabaseReloadWithDifferentOrdering = new DiagnosticInputHasherV2().hash(reordered);

        assertThat(List.of(first, second, afterRestart, afterDatabaseReloadWithDifferentOrdering))
                .containsOnly(first);
    }

    @Test
    void hashIsIndependentOfJvmCollectionIterationOrder() {
        DiagnosticInputV2 canonical = input(false, OBSERVATION_CAPTURED_AT, "PT30M", new BigDecimal("1.000000"));
        Set<EvidenceManifestItemSnapshot> unorderedManifest = new HashSet<>(canonical.manifestItems());
        DiagnosticInputV2 jvmOrdered = new DiagnosticInputV2(
                canonical.evidencePackageId(),
                canonical.tenantId(),
                canonical.shipmentId(),
                canonical.evidencePackageVersion(),
                canonical.contractSnapshotId(),
                canonical.policyVersionSet(),
                canonical.manifestChecksum(),
                canonical.sealedAt(),
                new ArrayList<>(unorderedManifest),
                canonical.shipment(),
                canonical.contractSnapshot(),
                canonical.observationEvidence(),
                canonical.qualityAssessment(),
                canonical.custodyWindows(),
                canonical.contractResponsiblePartyRules());

        assertThat(new DiagnosticInputHasherV2().hash(jvmOrdered)).isEqualTo(hasher.hash(canonical));
    }

    @Test
    void hashUsesImmutableSourceFactsButNotDerivedDiagnosisOutputs() {
        DiagnosticInputV2 input = input(false, OBSERVATION_CAPTURED_AT, "PT30M", new BigDecimal("1.000000"));
        String canonicalRepresentation = hasher.canonicalRepresentation(input);

        assertThat(canonicalRepresentation)
                .contains("DIAGNOSTIC_INPUT_CANONICAL_V2")
                .contains("manifestSourceModule")
                .contains("contractTermType")
                .contains("custodyParticipantId")
                .contains("observationTemperatureCelsius")
                .contains("qualityConfidenceScore");
        assertThat(canonicalRepresentation)
                .doesNotContain("breachInterval")
                .doesNotContain("custodyMatch")
                .doesNotContain("responsiblePartyRuleMatch")
                .doesNotContain("responsibilityPercentage")
                .doesNotContain("verdict");
    }

    @Test
    void immutableSourceFactChangeChangesHash() {
        DiagnosticInputV2 input = input(false, OBSERVATION_CAPTURED_AT, "PT30M", new BigDecimal("1.000000"));
        DiagnosticInputV2 changedQualityFact = input(false, OBSERVATION_CAPTURED_AT, "PT30M", new BigDecimal("0.990000"));

        assertThat(hasher.hash(changedQualityFact)).isNotEqualTo(hasher.hash(input));
    }

    @Test
    void v1HasherKeepsV1CanonicalFormat() {
        var v1Snapshot = DiagnosticInputHasherTest.snapshot(List.of(
                DiagnosticInputHasherTest.contractItem(),
                DiagnosticInputHasherTest.qualityItem(),
                DiagnosticInputHasherTest.observationItem(),
                DiagnosticInputHasherTest.custodyItem()));

        String v1Representation = new DiagnosticInputHasher().canonicalRepresentation(v1Snapshot);

        assertThat(v1Representation)
                .contains("DIAGNOSTIC_INPUT_CANONICAL_V1")
                .doesNotContain("DIAGNOSTIC_INPUT_CANONICAL_V2");
        assertThat(new DiagnosticInputHasher().hash(v1Snapshot))
                .isEqualTo(new DiagnosticInputHasher().hash(v1Snapshot));
    }

    private DiagnosticInputV2 input(
            boolean reversed,
            Instant observationCapturedAt,
            String maxExcursionDuration,
            BigDecimal qualityConfidenceScore) {
        List<EvidenceManifestItemSnapshot> manifestItems = manifestItems();
        List<CustodyWindowSnapshot> custodyWindows = custodyWindows();
        List<ContractSnapshotTermSnapshot> terms = contractTerms(maxExcursionDuration);
        List<UUID> importBatchIds = List.of(IMPORT_BATCH_1_ID, IMPORT_BATCH_2_ID);
        List<ObservationEvidenceItem> observations = observations();
        List<QualityAssessmentSnapshot.QualityAnomalySnapshot> anomalies = anomalies();
        if (reversed) {
            manifestItems = reversed(manifestItems);
            custodyWindows = reversed(custodyWindows);
            terms = reversed(terms);
            importBatchIds = reversed(importBatchIds);
            observations = reversed(observations);
            anomalies = reversed(anomalies);
        }
        return new DiagnosticInputV2(
                PACKAGE_ID,
                TENANT_ID,
                SHIPMENT_ID,
                3,
                CONTRACT_SNAPSHOT_ID,
                new PolicyVersionSet(
                        7,
                        "QUALITY_POLICY_V1",
                        "EVIDENCE_MANIFEST_POLICY_V1",
                        "DIAGNOSIS_POLICY_V2"),
                MANIFEST_CHECKSUM,
                SEALED_AT,
                manifestItems,
                new ShipmentEvidenceSnapshot(
                        SHIPMENT_ID,
                        TENANT_ID,
                        "CT-V2-HASH",
                        "IN_TRANSIT",
                        Instant.parse("2026-06-18T09:00:00Z"),
                        Instant.parse("2026-06-18T08:00:00Z"),
                        Instant.parse("2026-06-18T18:00:00Z"),
                        Instant.parse("2026-06-18T09:00:00Z"),
                        null,
                        custodyWindows),
                new ContractSnapshotSnapshot(
                        CONTRACT_SNAPSHOT_ID,
                        TENANT_ID,
                        SHIPMENT_ID,
                        7,
                        null,
                        ACTOR_ID,
                        CAPTURED_AT,
                        terms),
                new ObservationEvidenceSnapshot(
                        TENANT_ID,
                        SHIPMENT_ID,
                        observationCapturedAt,
                        importBatchIds,
                        observations),
                new QualityAssessmentSnapshot(
                        QUALITY_ASSESSMENT_ID,
                        TENANT_ID,
                        SHIPMENT_ID,
                        IMPORT_BATCH_1_ID,
                        "QUALITY_POLICY_V1",
                        qualityConfidenceScore,
                        new BigDecimal("1.000000"),
                        BigDecimal.ZERO,
                        BigDecimal.ZERO,
                        qualityConfidenceScore,
                        CAPTURED_AT,
                        anomalies),
                custodyWindows,
                terms.stream()
                        .filter(term -> "RESPONSIBLE_PARTY_RULE".equals(term.termType()))
                        .toList());
    }

    private List<EvidenceManifestItemSnapshot> manifestItems() {
        return List.of(
                manifestItem("shipmentcustody", "SHIPMENT_LIFECYCLE", SHIPMENT_ID.toString(), null, "b"),
                manifestItem("shipmentcustody", "CUSTODY_WINDOW", CUSTODY_WINDOW_1_ID.toString(), null, "c"),
                manifestItem("shipmentcustody", "CUSTODY_WINDOW", CUSTODY_WINDOW_2_ID.toString(), null, "d"),
                manifestItem("contractscompliance", "CONTRACT_SNAPSHOT", CONTRACT_SNAPSHOT_ID.toString(), "7", "e"),
                manifestItem("observationsinspections", "OBSERVATION_SET", SHIPMENT_ID.toString(),
                        OBSERVED_1_AT + "/" + OBSERVED_2_AT, "f"),
                manifestItem("observationsinspections", "OBSERVATION_IMPORT_BATCH", IMPORT_BATCH_1_ID.toString(), null, "0"),
                manifestItem("observationsinspections", "OBSERVATION_IMPORT_BATCH", IMPORT_BATCH_2_ID.toString(), null, "1"),
                manifestItem("dataqualitytrust", "QUALITY_ASSESSMENT", QUALITY_ASSESSMENT_ID.toString(),
                        "QUALITY_POLICY_V1", "2"));
    }

    private EvidenceManifestItemSnapshot manifestItem(
            String sourceModule,
            String referenceType,
            String referenceId,
            String referenceVersion,
            String contentHashPrefix) {
        String contentHash = contentHashPrefix.repeat(64);
        String canonicalKey = sourceModule + "|" + referenceType + "|" + referenceId + "|"
                + (referenceVersion == null ? "" : referenceVersion);
        return new EvidenceManifestItemSnapshot(
                UUID.nameUUIDFromBytes(canonicalKey.getBytes(StandardCharsets.UTF_8)),
                PACKAGE_ID,
                1,
                canonicalKey,
                sourceModule,
                referenceType,
                referenceId,
                referenceVersion,
                contentHash,
                CAPTURED_AT);
    }

    private <T> List<T> reversed(List<T> values) {
        List<T> reversed = new ArrayList<>(values);
        Collections.reverse(reversed);
        return reversed;
    }

    private List<CustodyWindowSnapshot> custodyWindows() {
        return List.of(
                new CustodyWindowSnapshot(
                        CUSTODY_WINDOW_1_ID,
                        SHIPMENT_ID,
                        SUPPLIER_ID,
                        "SUPPLIER",
                        "CUSTODY",
                        Instant.parse("2026-06-18T09:00:00Z"),
                        Instant.parse("2026-06-18T12:00:00Z")),
                new CustodyWindowSnapshot(
                        CUSTODY_WINDOW_2_ID,
                        SHIPMENT_ID,
                        CARRIER_ID,
                        "CARRIER",
                        "CUSTODY",
                        Instant.parse("2026-06-18T12:00:00Z"),
                        null));
    }

    private List<ContractSnapshotTermSnapshot> contractTerms(String maxExcursionDuration) {
        return List.of(
                new ContractSnapshotTermSnapshot(
                        TERM_1_ID,
                        CONTRACT_SNAPSHOT_ID,
                        "MAX_EXCURSION_DURATION",
                        "Master cold-chain agreement",
                        "Temperature excursions may not exceed thirty minutes.",
                        null,
                        null,
                        maxExcursionDuration,
                        null,
                        null,
                        null,
                        "MSA-4.2"),
                new ContractSnapshotTermSnapshot(
                        TERM_2_ID,
                        CONTRACT_SNAPSHOT_ID,
                        "RESPONSIBLE_PARTY_RULE",
                        "Master cold-chain agreement",
                        "Supplier is responsible before carrier handoff.",
                        null,
                        null,
                        null,
                        "SUPPLIER",
                        SUPPLIER_ID,
                        null,
                        "MSA-5.1"));
    }

    private List<ObservationEvidenceItem> observations() {
        return List.of(
                new ObservationEvidenceItem(
                        OBSERVATION_1_ID,
                        IMPORT_BATCH_1_ID,
                        IMPORT_ROW_1_ID,
                        "TEMPERATURE",
                        new BigDecimal("3.40"),
                        "CSV_IMPORT",
                        "logger-a",
                        OBSERVED_1_AT,
                        Instant.parse("2026-06-18T11:00:05Z")),
                new ObservationEvidenceItem(
                        OBSERVATION_2_ID,
                        IMPORT_BATCH_2_ID,
                        IMPORT_ROW_2_ID,
                        "TEMPERATURE",
                        new BigDecimal("7.0"),
                        "CSV_IMPORT",
                        "logger-b",
                        OBSERVED_2_AT,
                        Instant.parse("2026-06-18T12:00:05Z")));
    }

    private List<QualityAssessmentSnapshot.QualityAnomalySnapshot> anomalies() {
        return List.of(
                new QualityAssessmentSnapshot.QualityAnomalySnapshot(
                        ANOMALY_1_ID,
                        "GAP_DETECTED",
                        "GAP_WINDOW",
                        "2026-06-18T10:00:00Z/2026-06-18T10:15:00Z",
                        "Gap in observation stream.",
                        Instant.parse("2026-06-18T10:00:00Z"),
                        Instant.parse("2026-06-18T10:15:00Z")),
                new QualityAssessmentSnapshot.QualityAnomalySnapshot(
                        ANOMALY_2_ID,
                        "UNORDERED_ROW",
                        "OBSERVATION",
                        OBSERVATION_2_ID.toString(),
                        "Observation arrived out of order.",
                        null,
                        null));
    }
}
