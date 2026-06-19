package com.coldtrack.modules.diagnosis.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.coldtrack.modules.diagnosis.domain.DiagnosisOutbox;
import com.coldtrack.modules.diagnosis.domain.DiagnosisPolicyVersion;
import com.coldtrack.modules.diagnosis.domain.DiagnosticRun;
import com.coldtrack.modules.diagnosis.domain.DiagnosticRunId;
import com.coldtrack.modules.diagnosis.domain.DiagnosticRunRepository;
import com.coldtrack.shared.contracts.ContractSnapshotQueryContract;
import com.coldtrack.shared.contracts.ContractSnapshotSnapshot;
import com.coldtrack.shared.contracts.ContractSnapshotTermSnapshot;
import com.coldtrack.shared.contracts.CustodyWindowSnapshot;
import com.coldtrack.shared.contracts.EvidenceManifestItemSnapshot;
import com.coldtrack.shared.contracts.EvidencePackageQueryContract;
import com.coldtrack.shared.contracts.EvidencePackageSnapshot;
import com.coldtrack.shared.contracts.ObservationEvidenceItem;
import com.coldtrack.shared.contracts.ObservationEvidenceQueryContract;
import com.coldtrack.shared.contracts.ObservationEvidenceSnapshot;
import com.coldtrack.shared.contracts.PolicyVersionSet;
import com.coldtrack.shared.contracts.QualityAssessmentQueryContract;
import com.coldtrack.shared.contracts.QualityAssessmentSnapshot;
import com.coldtrack.shared.contracts.ShipmentEvidenceQueryContract;
import com.coldtrack.shared.contracts.ShipmentEvidenceSnapshot;
import com.coldtrack.shared.events.DomainEvent;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DiagnosticInputV2AssemblerTest {

    private static final UUID TENANT_ID = UUID.fromString("00000000-0000-0000-0000-000000004501");
    private static final UUID ACTOR_ID = UUID.fromString("00000000-0000-0000-0000-000000004502");
    private static final UUID SHIPMENT_ID = UUID.fromString("00000000-0000-0000-0000-000000004503");
    private static final UUID PACKAGE_ID = UUID.fromString("00000000-0000-0000-0000-000000004504");
    private static final UUID CONTRACT_SNAPSHOT_ID = UUID.fromString("00000000-0000-0000-0000-000000004505");
    private static final UUID RESPONSIBLE_PARTICIPANT_ID = UUID.fromString("00000000-0000-0000-0000-000000004506");
    private static final UUID CUSTODY_WINDOW_ID = UUID.fromString("00000000-0000-0000-0000-000000004507");
    private static final UUID IMPORT_BATCH_ID = UUID.fromString("00000000-0000-0000-0000-000000004508");
    private static final UUID OBSERVATION_ID = UUID.fromString("00000000-0000-0000-0000-000000004509");
    private static final UUID IMPORT_ROW_ID = UUID.fromString("00000000-0000-0000-0000-000000004510");
    private static final UUID QUALITY_ASSESSMENT_ID = UUID.fromString("00000000-0000-0000-0000-000000004511");
    private static final UUID CONTRACT_TERM_ID = UUID.fromString("00000000-0000-0000-0000-000000004512");
    private static final Instant SEALED_AT = Instant.parse("2026-06-18T14:00:00Z");
    private static final Instant CAPTURED_AT = Instant.parse("2026-06-18T14:00:01Z");
    private static final Instant CUSTODY_STARTED_AT = Instant.parse("2026-06-18T10:00:00Z");
    private static final Instant OBSERVED_AT = Instant.parse("2026-06-18T11:00:00Z");
    private static final String OBSERVATION_RANGE = OBSERVED_AT + "/" + OBSERVED_AT;

    private final SealedManifestVerificationService verifier = new SealedManifestVerificationService();

    @Test
    void assemblesV2InputOnlyFromSealedManifestReferencesAndVerifiedSnapshots() {
        Fixture fixture = validFixture();
        DiagnosticInputV2Assembler assembler = fixture.assembler();

        var input = assembler.assemble(fixture.evidencePackage);

        assertThat(input.policyVersionSet().diagnosisPolicyVersion()).isEqualTo("DIAGNOSIS_POLICY_V2");
        assertThat(input.shipment()).isEqualTo(fixture.shipment);
        assertThat(input.contractSnapshot()).isEqualTo(fixture.contractSnapshot);
        assertThat(input.observationEvidence()).isEqualTo(fixture.observationEvidence);
        assertThat(input.qualityAssessment()).isEqualTo(fixture.qualityAssessment);
        assertThat(input.custodyWindows()).containsExactly(fixture.custodyWindow);
        assertThat(input.contractResponsiblePartyRules()).containsExactly(fixture.responsiblePartyRule);
        assertThat(input.custodyWindows().get(0).participantId()).isEqualTo(RESPONSIBLE_PARTICIPANT_ID);
        assertThat(input.custodyWindows().get(0).participantRole()).isEqualTo("SUPPLIER");
        assertThat(input.contractResponsiblePartyRules().get(0).responsibleParticipantId())
                .isEqualTo(RESPONSIBLE_PARTICIPANT_ID);
        assertThat(input.contractResponsiblePartyRules().get(0).responsiblePartyType()).isEqualTo("SUPPLIER");

        assertThat(fixture.shipmentContract.requestedShipmentIds).containsExactly(SHIPMENT_ID);
        assertThat(fixture.contractContract.requestedSnapshotIds).containsExactly(CONTRACT_SNAPSHOT_ID);
        assertThat(fixture.qualityContract.requestedAssessmentIds).containsExactly(QUALITY_ASSESSMENT_ID);
        assertThat(fixture.observationContract.requestedFrom).containsExactly(OBSERVED_AT);
        assertThat(fixture.observationContract.requestedTo).containsExactly(OBSERVED_AT);
    }

    @Test
    void sourceHashMismatchRejectsRunBeforeV2PolicyEvaluation() {
        Fixture fixture = validFixture();
        QualityAssessmentSnapshot changedQualityAssessment = new QualityAssessmentSnapshot(
                fixture.qualityAssessment.assessmentId(),
                fixture.qualityAssessment.tenantId(),
                fixture.qualityAssessment.shipmentId(),
                fixture.qualityAssessment.sourceBatchId(),
                fixture.qualityAssessment.policyVersion(),
                new BigDecimal("0.910000"),
                fixture.qualityAssessment.baseScore(),
                fixture.qualityAssessment.gapPenalty(),
                fixture.qualityAssessment.unorderedPenalty(),
                fixture.qualityAssessment.finalScore(),
                fixture.qualityAssessment.evaluatedAt(),
                fixture.qualityAssessment.anomalies());
        fixture.qualityContract.snapshot = changedQualityAssessment;
        FakeDiagnosticRunRepository repository = new FakeDiagnosticRunRepository();
        FakeDiagnosisOutbox outbox = new FakeDiagnosisOutbox();
        RunDiagnosisService service = new RunDiagnosisService(
                new FakeEvidencePackageQueryContract(fixture.evidencePackage),
                repository,
                outbox,
                fixture.assembler());

        assertThatThrownBy(() -> service.runDiagnosis(
                TENANT_ID,
                ACTOR_ID,
                SHIPMENT_ID,
                PACKAGE_ID,
                null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Sealed manifest content hash mismatch")
                .hasMessageNotContaining("not implemented");

        assertThat(repository.appendedRuns).isEmpty();
        assertThat(outbox.events).isEmpty();
    }

    @Test
    void manifestChecksumMismatchRejectsBeforeSourceReads() {
        Fixture fixture = validFixture();
        EvidencePackageSnapshot tamperedPackage = new EvidencePackageSnapshot(
                fixture.evidencePackage.packageId(),
                fixture.evidencePackage.tenantId(),
                fixture.evidencePackage.shipmentId(),
                fixture.evidencePackage.version(),
                fixture.evidencePackage.contractSnapshotId(),
                fixture.evidencePackage.policyVersionSet(),
                "ffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff",
                fixture.evidencePackage.manifestItemCount(),
                fixture.evidencePackage.sealedAt(),
                fixture.evidencePackage.manifestItems());

        assertThatThrownBy(() -> fixture.assembler().assemble(tamperedPackage))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Sealed manifest checksum mismatch");

        assertThat(fixture.shipmentContract.requestedShipmentIds).isEmpty();
        assertThat(fixture.contractContract.requestedSnapshotIds).isEmpty();
        assertThat(fixture.observationContract.requestedFrom).isEmpty();
        assertThat(fixture.qualityContract.requestedAssessmentIds).isEmpty();
    }

    @Test
    void missingRequiredManifestReferenceRejectsBeforeUnsealedRead() {
        Fixture fixture = validFixture();
        List<EvidenceManifestItemSnapshot> withoutShipmentReference = fixture.evidencePackage.manifestItems().stream()
                .filter(item -> !SealedManifestVerificationService.SHIPMENT_LIFECYCLE.equals(item.referenceType()))
                .toList();
        EvidencePackageSnapshot packageWithoutShipmentReference = evidencePackage(withoutShipmentReference);

        assertThatThrownBy(() -> fixture.assembler().assemble(packageWithoutShipmentReference))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Sealed manifest is missing shipmentcustody SHIPMENT_LIFECYCLE");

        assertThat(fixture.shipmentContract.requestedShipmentIds).isEmpty();
        assertThat(fixture.contractContract.requestedSnapshotIds).isEmpty();
        assertThat(fixture.observationContract.requestedFrom).isEmpty();
        assertThat(fixture.qualityContract.requestedAssessmentIds).isEmpty();
    }

    private Fixture validFixture() {
        CustodyWindowSnapshot custodyWindow = new CustodyWindowSnapshot(
                CUSTODY_WINDOW_ID,
                SHIPMENT_ID,
                RESPONSIBLE_PARTICIPANT_ID,
                "SUPPLIER",
                "CUSTODY",
                CUSTODY_STARTED_AT,
                null);
        ShipmentEvidenceSnapshot shipment = new ShipmentEvidenceSnapshot(
                SHIPMENT_ID,
                TENANT_ID,
                "CT-V2-001",
                "IN_TRANSIT",
                CUSTODY_STARTED_AT,
                null,
                null,
                CUSTODY_STARTED_AT,
                null,
                List.of(custodyWindow));
        ContractSnapshotTermSnapshot responsiblePartyRule = new ContractSnapshotTermSnapshot(
                CONTRACT_TERM_ID,
                CONTRACT_SNAPSHOT_ID,
                "RESPONSIBLE_PARTY_RULE",
                "Master cold-chain agreement",
                "Supplier is responsible before carrier handoff.",
                null,
                null,
                null,
                "SUPPLIER",
                RESPONSIBLE_PARTICIPANT_ID,
                null,
                "MSA-5.1");
        ContractSnapshotSnapshot contractSnapshot = new ContractSnapshotSnapshot(
                CONTRACT_SNAPSHOT_ID,
                TENANT_ID,
                SHIPMENT_ID,
                7,
                null,
                ACTOR_ID,
                CAPTURED_AT,
                List.of(responsiblePartyRule));
        ObservationEvidenceSnapshot observationEvidence = new ObservationEvidenceSnapshot(
                TENANT_ID,
                SHIPMENT_ID,
                CAPTURED_AT,
                List.of(IMPORT_BATCH_ID),
                List.of(new ObservationEvidenceItem(
                        OBSERVATION_ID,
                        IMPORT_BATCH_ID,
                        IMPORT_ROW_ID,
                        "TEMPERATURE",
                        new BigDecimal("3.4"),
                        "CSV_IMPORT",
                        "logger-a",
                        OBSERVED_AT,
                        CAPTURED_AT)));
        QualityAssessmentSnapshot qualityAssessment = new QualityAssessmentSnapshot(
                QUALITY_ASSESSMENT_ID,
                TENANT_ID,
                SHIPMENT_ID,
                IMPORT_BATCH_ID,
                "QUALITY_POLICY_V1",
                new BigDecimal("1.000000"),
                new BigDecimal("1.000000"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                new BigDecimal("1.000000"),
                CAPTURED_AT,
                List.of());
        List<EvidenceManifestItemSnapshot> manifestItems = List.of(
                item(SealedManifestVerificationService.SHIPMENTCUSTODY,
                        SealedManifestVerificationService.SHIPMENT_LIFECYCLE,
                        SHIPMENT_ID.toString(),
                        null,
                        verifier.contentHash(shipment)),
                item(SealedManifestVerificationService.SHIPMENTCUSTODY,
                        SealedManifestVerificationService.CUSTODY_WINDOW,
                        CUSTODY_WINDOW_ID.toString(),
                        null,
                        verifier.contentHash(custodyWindow)),
                item(SealedManifestVerificationService.CONTRACTSCOMPLIANCE,
                        SealedManifestVerificationService.CONTRACT_SNAPSHOT,
                        CONTRACT_SNAPSHOT_ID.toString(),
                        "7",
                        verifier.contentHash(contractSnapshot)),
                item(SealedManifestVerificationService.OBSERVATIONSINSPECTIONS,
                        SealedManifestVerificationService.OBSERVATION_SET,
                        SHIPMENT_ID.toString(),
                        OBSERVATION_RANGE,
                        verifier.contentHash(observationEvidence)),
                item(SealedManifestVerificationService.OBSERVATIONSINSPECTIONS,
                        SealedManifestVerificationService.OBSERVATION_IMPORT_BATCH,
                        IMPORT_BATCH_ID.toString(),
                        null,
                        verifier.contentHash(observationEvidence, IMPORT_BATCH_ID)),
                item(SealedManifestVerificationService.DATAQUALITYTRUST,
                        SealedManifestVerificationService.QUALITY_ASSESSMENT,
                        QUALITY_ASSESSMENT_ID.toString(),
                        "QUALITY_POLICY_V1",
                        verifier.contentHash(qualityAssessment)),
                item(SealedManifestVerificationService.EVIDENCE,
                        SealedManifestVerificationService.INSPECTION_SET,
                        "EMPTY_INSPECTION_SET:" + SHIPMENT_ID,
                        "SPRINT_3_EMPTY_INSPECTION_SET",
                        verifier.emptyInspectionSetHash(TENANT_ID, SHIPMENT_ID)));
        FakeShipmentEvidenceQueryContract shipmentContract = new FakeShipmentEvidenceQueryContract(shipment);
        FakeContractSnapshotQueryContract contractContract = new FakeContractSnapshotQueryContract(contractSnapshot);
        FakeObservationEvidenceQueryContract observationContract =
                new FakeObservationEvidenceQueryContract(observationEvidence);
        FakeQualityAssessmentQueryContract qualityContract = new FakeQualityAssessmentQueryContract(qualityAssessment);
        return new Fixture(
                evidencePackage(manifestItems),
                shipment,
                custodyWindow,
                contractSnapshot,
                responsiblePartyRule,
                observationEvidence,
                qualityAssessment,
                shipmentContract,
                contractContract,
                observationContract,
                qualityContract);
    }

    private EvidencePackageSnapshot evidencePackage(List<EvidenceManifestItemSnapshot> manifestItems) {
        EvidencePackageSnapshot withoutChecksum = new EvidencePackageSnapshot(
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
                "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
                manifestItems.size(),
                SEALED_AT,
                manifestItems);
        return new EvidencePackageSnapshot(
                withoutChecksum.packageId(),
                withoutChecksum.tenantId(),
                withoutChecksum.shipmentId(),
                withoutChecksum.version(),
                withoutChecksum.contractSnapshotId(),
                withoutChecksum.policyVersionSet(),
                verifier.manifestChecksum(withoutChecksum),
                withoutChecksum.manifestItemCount(),
                withoutChecksum.sealedAt(),
                withoutChecksum.manifestItems());
    }

    private EvidenceManifestItemSnapshot item(
            String sourceModule,
            String referenceType,
            String referenceId,
            String referenceVersion,
            String contentHash) {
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

    private record Fixture(
            EvidencePackageSnapshot evidencePackage,
            ShipmentEvidenceSnapshot shipment,
            CustodyWindowSnapshot custodyWindow,
            ContractSnapshotSnapshot contractSnapshot,
            ContractSnapshotTermSnapshot responsiblePartyRule,
            ObservationEvidenceSnapshot observationEvidence,
            QualityAssessmentSnapshot qualityAssessment,
            FakeShipmentEvidenceQueryContract shipmentContract,
            FakeContractSnapshotQueryContract contractContract,
            FakeObservationEvidenceQueryContract observationContract,
            FakeQualityAssessmentQueryContract qualityContract) {

        DiagnosticInputV2Assembler assembler() {
            return new DiagnosticInputV2Assembler(
                    shipmentContract,
                    contractContract,
                    observationContract,
                    qualityContract,
                    new SealedManifestVerificationService());
        }
    }

    private static final class FakeShipmentEvidenceQueryContract implements ShipmentEvidenceQueryContract {

        private final ShipmentEvidenceSnapshot snapshot;
        private final List<UUID> requestedShipmentIds = new ArrayList<>();

        private FakeShipmentEvidenceQueryContract(ShipmentEvidenceSnapshot snapshot) {
            this.snapshot = snapshot;
        }

        @Override
        public Optional<ShipmentEvidenceSnapshot> getShipmentEvidence(UUID tenantId, UUID shipmentId) {
            requestedShipmentIds.add(shipmentId);
            if (TENANT_ID.equals(tenantId) && SHIPMENT_ID.equals(shipmentId)) {
                return Optional.of(snapshot);
            }
            return Optional.empty();
        }
    }

    private static final class FakeContractSnapshotQueryContract implements ContractSnapshotQueryContract {

        private final ContractSnapshotSnapshot snapshot;
        private final List<UUID> requestedSnapshotIds = new ArrayList<>();

        private FakeContractSnapshotQueryContract(ContractSnapshotSnapshot snapshot) {
            this.snapshot = snapshot;
        }

        @Override
        public Optional<ContractSnapshotSnapshot> getContractSnapshot(UUID tenantId, UUID snapshotId) {
            requestedSnapshotIds.add(snapshotId);
            if (TENANT_ID.equals(tenantId) && CONTRACT_SNAPSHOT_ID.equals(snapshotId)) {
                return Optional.of(snapshot);
            }
            return Optional.empty();
        }

        @Override
        public Optional<ContractSnapshotSnapshot> getLatestContractSnapshot(UUID tenantId, UUID shipmentId) {
            return Optional.empty();
        }
    }

    private static final class FakeObservationEvidenceQueryContract implements ObservationEvidenceQueryContract {

        private final ObservationEvidenceSnapshot snapshot;
        private final List<Instant> requestedFrom = new ArrayList<>();
        private final List<Instant> requestedTo = new ArrayList<>();

        private FakeObservationEvidenceQueryContract(ObservationEvidenceSnapshot snapshot) {
            this.snapshot = snapshot;
        }

        @Override
        public Optional<ObservationEvidenceSnapshot> getObservationEvidence(
                UUID tenantId,
                UUID shipmentId,
                Instant fromInclusive,
                Instant toExclusive) {
            requestedFrom.add(fromInclusive);
            requestedTo.add(toExclusive);
            if (TENANT_ID.equals(tenantId)
                    && SHIPMENT_ID.equals(shipmentId)
                    && OBSERVED_AT.equals(fromInclusive)
                    && OBSERVED_AT.equals(toExclusive)) {
                return Optional.of(snapshot);
            }
            return Optional.empty();
        }
    }

    private static final class FakeQualityAssessmentQueryContract implements QualityAssessmentQueryContract {

        private QualityAssessmentSnapshot snapshot;
        private final List<UUID> requestedAssessmentIds = new ArrayList<>();

        private FakeQualityAssessmentQueryContract(QualityAssessmentSnapshot snapshot) {
            this.snapshot = snapshot;
        }

        @Override
        public Optional<QualityAssessmentSnapshot> getLatestCompletedAssessment(UUID tenantId, UUID shipmentId) {
            return Optional.empty();
        }

        @Override
        public Optional<QualityAssessmentSnapshot> getAssessment(UUID tenantId, UUID assessmentId) {
            requestedAssessmentIds.add(assessmentId);
            if (TENANT_ID.equals(tenantId) && QUALITY_ASSESSMENT_ID.equals(assessmentId)) {
                return Optional.of(snapshot);
            }
            return Optional.empty();
        }
    }

    private static final class FakeEvidencePackageQueryContract implements EvidencePackageQueryContract {

        private final EvidencePackageSnapshot snapshot;

        private FakeEvidencePackageQueryContract(EvidencePackageSnapshot snapshot) {
            this.snapshot = snapshot;
        }

        @Override
        public Optional<EvidencePackageSnapshot> getEvidencePackage(UUID tenantId, UUID packageId) {
            if (TENANT_ID.equals(tenantId) && PACKAGE_ID.equals(packageId)) {
                return Optional.of(snapshot);
            }
            return Optional.empty();
        }
    }

    private static final class FakeDiagnosticRunRepository implements DiagnosticRunRepository {

        private final List<DiagnosticRun> appendedRuns = new ArrayList<>();

        @Override
        public void append(DiagnosticRun diagnosticRun) {
            appendedRuns.add(diagnosticRun);
        }

        @Override
        public Optional<DiagnosticRun> readById(UUID tenantId, DiagnosticRunId runId) {
            return Optional.empty();
        }

        @Override
        public Optional<DiagnosticRun> readByEvidencePackageAndPolicyVersion(
                UUID tenantId,
                UUID evidencePackageId,
                DiagnosisPolicyVersion policyVersion) {
            return Optional.empty();
        }

        @Override
        public List<DiagnosticRun> readByShipment(UUID tenantId, UUID shipmentId, int offset, int limit) {
            return List.of();
        }
    }

    private static final class FakeDiagnosisOutbox implements DiagnosisOutbox {

        private final List<DomainEvent> events = new ArrayList<>();

        @Override
        public void append(Collection<? extends DomainEvent> events) {
            this.events.addAll(events);
        }
    }
}
