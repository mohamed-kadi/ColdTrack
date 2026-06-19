package com.coldtrack.modules.diagnosis.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.coldtrack.modules.diagnosis.domain.DiagnosisOutbox;
import com.coldtrack.modules.diagnosis.domain.DiagnosisPolicyVersion;
import com.coldtrack.modules.diagnosis.domain.DiagnosticInputV2;
import com.coldtrack.modules.diagnosis.domain.DiagnosticRun;
import com.coldtrack.modules.diagnosis.domain.DiagnosticRunId;
import com.coldtrack.modules.diagnosis.domain.DiagnosticRunRepository;
import com.coldtrack.shared.contracts.EvidenceManifestItemSnapshot;
import com.coldtrack.shared.contracts.EvidencePackageQueryContract;
import com.coldtrack.shared.contracts.EvidencePackageSnapshot;
import com.coldtrack.shared.contracts.PolicyVersionSet;
import com.coldtrack.shared.events.DomainEvent;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RunDiagnosisServicePolicyVersionTest {

    private static final UUID TENANT_ID = UUID.fromString("00000000-0000-0000-0000-000000004201");
    private static final UUID ACTOR_ID = UUID.fromString("00000000-0000-0000-0000-000000004202");
    private static final UUID SHIPMENT_ID = UUID.fromString("00000000-0000-0000-0000-000000004203");
    private static final UUID PACKAGE_ID = UUID.fromString("00000000-0000-0000-0000-000000004204");
    private static final UUID CONTRACT_SNAPSHOT_ID = UUID.fromString("00000000-0000-0000-0000-000000004205");
    private static final Instant SEALED_AT = Instant.parse("2026-06-18T13:00:00Z");
    private static final Instant CAPTURED_AT = Instant.parse("2026-06-18T13:00:01Z");
    private static final String MANIFEST_CHECKSUM =
            "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";

    @Test
    void v1EvidencePackageDefaultsToV1PolicyAndKeepsV1Behavior() {
        FakeDiagnosticRunRepository repository = new FakeDiagnosticRunRepository();
        FakeDiagnosisOutbox outbox = new FakeDiagnosisOutbox();
        RunDiagnosisService service = service(snapshot("DIAGNOSIS_POLICY_V1"), repository, outbox);

        DiagnosticRunView view = service.runDiagnosis(TENANT_ID, ACTOR_ID, SHIPMENT_ID, PACKAGE_ID, null);

        assertThat(view.diagnosisPolicyVersion()).isEqualTo("DIAGNOSIS_POLICY_V1");
        assertThat(view.policyVersionSet().diagnosisPolicyVersion()).isEqualTo("DIAGNOSIS_POLICY_V1");
        assertThat(view.outcome()).isEqualTo("NO_BREACH");
        assertThat(view.ruleEvaluations()).hasSize(4);
        assertThat(repository.readPolicyVersions).containsExactly(DiagnosisPolicyVersion.DIAGNOSIS_POLICY_V1);
        assertThat(repository.appendedRuns).hasSize(1);
        assertThat(outbox.events).hasSize(1);
    }

    @Test
    void explicitV1RequestRunsOnlyWhenSealedEvidencePackageUsesV1() {
        FakeDiagnosticRunRepository repository = new FakeDiagnosticRunRepository();
        RunDiagnosisService service = service(snapshot("DIAGNOSIS_POLICY_V1"), repository, new FakeDiagnosisOutbox());

        DiagnosticRunView view = service.runDiagnosis(
                TENANT_ID,
                ACTOR_ID,
                SHIPMENT_ID,
                PACKAGE_ID,
                " DIAGNOSIS_POLICY_V1 ");

        assertThat(view.diagnosisPolicyVersion()).isEqualTo("DIAGNOSIS_POLICY_V1");
        assertThat(repository.readPolicyVersions).containsExactly(DiagnosisPolicyVersion.DIAGNOSIS_POLICY_V1);
    }

    @Test
    void v2CanBeSelectedFromV2EvidencePackageButIsNotExecutableUntilV2PolicyExists() {
        FakeDiagnosticRunRepository repository = new FakeDiagnosticRunRepository();
        FakeDiagnosisOutbox outbox = new FakeDiagnosisOutbox();
        RunDiagnosisService service = service(snapshot("DIAGNOSIS_POLICY_V2"), repository, outbox);

        assertThatThrownBy(() -> service.runDiagnosis(TENANT_ID, ACTOR_ID, SHIPMENT_ID, PACKAGE_ID, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Diagnosis policy version DIAGNOSIS_POLICY_V2 is recognized but not implemented");

        assertThat(repository.readPolicyVersions).containsExactly(DiagnosisPolicyVersion.DIAGNOSIS_POLICY_V2);
        assertThat(repository.appendedRuns).isEmpty();
        assertThat(outbox.events).isEmpty();
    }

    @Test
    void requestedPolicyMustMatchSealedEvidencePackagePolicyVersion() {
        FakeDiagnosticRunRepository repository = new FakeDiagnosticRunRepository();
        RunDiagnosisService service = service(snapshot("DIAGNOSIS_POLICY_V1"), repository, new FakeDiagnosisOutbox());

        assertThatThrownBy(() -> service.runDiagnosis(
                TENANT_ID,
                ACTOR_ID,
                SHIPMENT_ID,
                PACKAGE_ID,
                "DIAGNOSIS_POLICY_V2"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Requested diagnosis policy version must match evidence package policy version");

        assertThat(repository.readPolicyVersions).isEmpty();
        assertThat(repository.appendedRuns).isEmpty();
    }

    @Test
    void unknownPolicyVersionFailsClearlyBeforeDispatch() {
        FakeDiagnosticRunRepository repository = new FakeDiagnosticRunRepository();
        RunDiagnosisService service = service(snapshot("DIAGNOSIS_POLICY_V1"), repository, new FakeDiagnosisOutbox());

        assertThatThrownBy(() -> service.runDiagnosis(
                TENANT_ID,
                ACTOR_ID,
                SHIPMENT_ID,
                PACKAGE_ID,
                "DIAGNOSIS_POLICY_V9"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Unsupported diagnosis policy version: DIAGNOSIS_POLICY_V9");

        assertThat(repository.readPolicyVersions).isEmpty();
        assertThat(repository.appendedRuns).isEmpty();
    }

    private RunDiagnosisService service(
            EvidencePackageSnapshot snapshot,
            FakeDiagnosticRunRepository repository,
            FakeDiagnosisOutbox outbox) {
        return new RunDiagnosisService(
                new FakeEvidencePackageQueryContract(snapshot),
                repository,
                outbox,
                new PassingDiagnosticInputV2Assembler());
    }

    private EvidencePackageSnapshot snapshot(String diagnosisPolicyVersion) {
        List<EvidenceManifestItemSnapshot> items = List.of(
                item(1, "contractscompliance", "CONTRACT_SNAPSHOT", CONTRACT_SNAPSHOT_ID.toString(), "7"),
                item(2, "dataqualitytrust", "QUALITY_ASSESSMENT", "00000000-0000-0000-0000-000000004301",
                        "QUALITY_POLICY_V1"),
                item(3, "observationsinspections", "OBSERVATION_SET", SHIPMENT_ID.toString(),
                        "2026-06-18T12:00:00Z/2026-06-18T13:00:00Z"),
                item(4, "shipmentcustody", "CUSTODY_WINDOW", "00000000-0000-0000-0000-000000004401", null));
        return new EvidencePackageSnapshot(
                PACKAGE_ID,
                TENANT_ID,
                SHIPMENT_ID,
                3,
                CONTRACT_SNAPSHOT_ID,
                new PolicyVersionSet(
                        7,
                        "QUALITY_POLICY_V1",
                        "EVIDENCE_MANIFEST_POLICY_V1",
                        diagnosisPolicyVersion),
                MANIFEST_CHECKSUM,
                items.size(),
                SEALED_AT,
                items);
    }

    private EvidenceManifestItemSnapshot item(
            int canonicalOrder,
            String sourceModule,
            String referenceType,
            String referenceId,
            String referenceVersion) {
        String contentHash = switch (referenceType) {
            case "CONTRACT_SNAPSHOT" -> "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb";
            case "QUALITY_ASSESSMENT" -> "cccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccc";
            case "OBSERVATION_SET" -> "dddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddd";
            case "CUSTODY_WINDOW" -> "eeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeee";
            default -> throw new IllegalArgumentException("Unexpected reference type");
        };
        return new EvidenceManifestItemSnapshot(
                UUID.nameUUIDFromBytes((sourceModule + referenceType + canonicalOrder)
                        .getBytes(StandardCharsets.UTF_8)),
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

        private final List<DiagnosisPolicyVersion> readPolicyVersions = new ArrayList<>();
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
            readPolicyVersions.add(policyVersion);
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

    private static final class PassingDiagnosticInputV2Assembler extends DiagnosticInputV2Assembler {

        private PassingDiagnosticInputV2Assembler() {
            super(null, null, null, null, null);
        }

        @Override
        public DiagnosticInputV2 assemble(EvidencePackageSnapshot evidencePackage) {
            return null;
        }
    }
}
