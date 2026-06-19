package com.coldtrack.modules.evidence.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.coldtrack.modules.evidence.domain.events.EvidenceManifestCreated;
import com.coldtrack.shared.contracts.PolicyVersionSet;
import com.coldtrack.shared.events.DomainEvent;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EvidencePackageTest {

    private static final UUID TENANT_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID SHIPMENT_ID = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID CONTRACT_SNAPSHOT_ID = UUID.fromString("00000000-0000-0000-0000-000000000003");
    private static final UUID ACTOR_ID = UUID.fromString("00000000-0000-0000-0000-000000000004");
    private static final UUID CORRELATION_ID = UUID.fromString("00000000-0000-0000-0000-000000000005");
    private static final Instant SEALED_AT = Instant.parse("2026-06-01T12:00:00Z");
    private static final PolicyVersionSet POLICY_VERSION_SET = new PolicyVersionSet(
            1,
            "QUALITY_POLICY_V1",
            "EVIDENCE_MANIFEST_POLICY_V1",
            "DIAGNOSIS_POLICY_V1");

    @Test
    void sealedPackageRequiresAndPreservesPolicyVersionSet() {
        EvidencePackage evidencePackage = packageWith(List.of(contractSnapshotItem(), qualityAssessmentItem()));

        assertThat(evidencePackage.policyVersionSet()).isEqualTo(POLICY_VERSION_SET);
        assertThat(evidencePackage.manifestPolicyVersion())
                .isEqualTo(EvidenceManifestPolicyVersion.EVIDENCE_MANIFEST_POLICY_V1);
        assertThat(evidencePackage.checksum()).isEqualTo(new EvidenceManifestHasher().hash(evidencePackage.manifestItems()));

        List<DomainEvent> events = evidencePackage.pullDomainEvents();
        assertThat(events).hasSize(1);
        assertThat(events.get(0)).isInstanceOf(EvidenceManifestCreated.class);
        EvidenceManifestCreated event = (EvidenceManifestCreated) events.get(0);
        assertEventEnvelope(event, evidencePackage.id().value());
        assertThat(event.policyVersionSet()).isEqualTo(POLICY_VERSION_SET);
        assertThat(event.manifestChecksum()).isEqualTo(evidencePackage.checksum().value());
        assertThat(event.itemCount()).isEqualTo(2);
        assertThat(evidencePackage.pullDomainEvents()).isEmpty();
    }

    @Test
    void rejectsMissingPolicyVersionSetAndDuplicateManifestReferences() {
        assertThatThrownBy(() -> EvidencePackage.seal(
                        TENANT_ID,
                        SHIPMENT_ID,
                        EvidencePackageVersion.first(),
                        CONTRACT_SNAPSHOT_ID,
                        null,
                        List.of(contractSnapshotItem()),
                        ACTOR_ID,
                        CORRELATION_ID,
                        SEALED_AT))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("Policy version set");

        EvidenceManifestItem duplicated = contractSnapshotItem();
        assertThatThrownBy(() -> packageWith(List.of(duplicated, duplicated)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("unique");
    }

    @Test
    void packageStoresCanonicalManifestOrder() {
        EvidenceManifestItem contract = contractSnapshotItem();
        EvidenceManifestItem quality = qualityAssessmentItem();
        EvidencePackage evidencePackage = packageWith(List.of(quality, contract));

        assertThat(evidencePackage.manifestItems())
                .extracting(EvidenceManifestItem::canonicalKey)
                .containsExactly(
                        contract.canonicalKey(),
                        quality.canonicalKey());
    }

    private EvidencePackage packageWith(List<EvidenceManifestItem> items) {
        return EvidencePackage.seal(
                TENANT_ID,
                SHIPMENT_ID,
                EvidencePackageVersion.first(),
                CONTRACT_SNAPSHOT_ID,
                POLICY_VERSION_SET,
                items,
                ACTOR_ID,
                CORRELATION_ID,
                SEALED_AT);
    }

    private EvidenceManifestItem contractSnapshotItem() {
        return EvidenceManifestItem.referenced(
                EvidenceSourceModule.CONTRACTSCOMPLIANCE,
                EvidenceReferenceType.CONTRACT_SNAPSHOT,
                EvidenceReferenceId.of(CONTRACT_SNAPSHOT_ID.toString()),
                EvidenceReferenceVersion.of("1"),
                EvidenceContentHash.of("aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"),
                SEALED_AT);
    }

    private EvidenceManifestItem qualityAssessmentItem() {
        return EvidenceManifestItem.referenced(
                EvidenceSourceModule.DATAQUALITYTRUST,
                EvidenceReferenceType.QUALITY_ASSESSMENT,
                EvidenceReferenceId.of("quality-assessment-1"),
                EvidenceReferenceVersion.of("QUALITY_POLICY_V1"),
                EvidenceContentHash.of("bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"),
                SEALED_AT);
    }

    private void assertEventEnvelope(DomainEvent event, UUID aggregateId) {
        assertThat(event.eventId()).isNotNull();
        assertThat(event.eventType()).isEqualTo("EvidenceManifestCreated");
        assertThat(event.eventVersion()).isEqualTo(1);
        assertThat(event.tenantId()).isEqualTo(TENANT_ID);
        assertThat(event.actorId()).isEqualTo(ACTOR_ID);
        assertThat(event.aggregateId()).isEqualTo(aggregateId);
        assertThat(event.correlationId()).isEqualTo(CORRELATION_ID);
        assertThat(event.causationId()).isNull();
        assertThat(event.occurredAt()).isEqualTo(SEALED_AT);
        assertThat(event.recordedAt()).isNotNull();
    }
}
