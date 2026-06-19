package com.coldtrack.modules.evidence.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EvidenceManifestHasherTest {

    private static final Instant CAPTURED_AT = Instant.parse("2026-06-01T12:00:00Z");

    private final EvidenceManifestHasher hasher = new EvidenceManifestHasher();

    @Test
    void canonicalOrderingIsExplicitAndIndependentOfInputOrder() {
        EvidenceManifestItem quality = item(
                "00000000-0000-0000-0000-000000000001",
                EvidenceSourceModule.DATAQUALITYTRUST,
                EvidenceReferenceType.QUALITY_ASSESSMENT,
                "quality-1",
                "QUALITY_POLICY_V1",
                "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb");
        EvidenceManifestItem shipment = item(
                "00000000-0000-0000-0000-000000000002",
                EvidenceSourceModule.SHIPMENTCUSTODY,
                EvidenceReferenceType.SHIPMENT_LIFECYCLE,
                "shipment-1",
                null,
                "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa");
        EvidenceManifestItem observation = item(
                "00000000-0000-0000-0000-000000000003",
                EvidenceSourceModule.OBSERVATIONSINSPECTIONS,
                EvidenceReferenceType.OBSERVATION_SET,
                "observation-set-1",
                "2026-06-01T00:00:00Z/2026-06-01T12:00:00Z",
                "cccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccc");

        List<EvidenceManifestItem> ordered = hasher.canonicalOrder(List.of(quality, shipment, observation));

        assertThat(ordered)
                .extracting(EvidenceManifestItem::canonicalKey)
                .containsExactly(
                        quality.canonicalKey(),
                        observation.canonicalKey(),
                        shipment.canonicalKey());
    }

    @Test
    void checksumDoesNotDependOnDatabaseInsertionOrder() {
        EvidenceManifestItem first = item(
                "00000000-0000-0000-0000-000000000011",
                EvidenceSourceModule.CONTRACTSCOMPLIANCE,
                EvidenceReferenceType.CONTRACT_SNAPSHOT,
                "contract-snapshot-1",
                "1",
                "dddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddd");
        EvidenceManifestItem second = item(
                "00000000-0000-0000-0000-000000000012",
                EvidenceSourceModule.OBSERVATIONSINSPECTIONS,
                EvidenceReferenceType.OBSERVATION_IMPORT_BATCH,
                "batch-1",
                null,
                "eeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeeee");
        EvidenceManifestItem third = item(
                "00000000-0000-0000-0000-000000000013",
                EvidenceSourceModule.SHIPMENTCUSTODY,
                EvidenceReferenceType.CUSTODY_WINDOW,
                "custody-1",
                null,
                "ffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffffff");

        EvidencePackageChecksum checksum = hasher.hash(List.of(first, second, third));
        EvidencePackageChecksum reversedChecksum = hasher.hash(List.of(third, second, first));

        assertThat(reversedChecksum).isEqualTo(checksum);
    }

    @Test
    void sameManifestItemSetProducesSameChecksumAcrossGeneratedItemIds() {
        EvidenceManifestItem original = item(
                "00000000-0000-0000-0000-000000000021",
                EvidenceSourceModule.DATAQUALITYTRUST,
                EvidenceReferenceType.QUALITY_ASSESSMENT,
                "quality-1",
                "QUALITY_POLICY_V1",
                "1111111111111111111111111111111111111111111111111111111111111111");
        EvidenceManifestItem sameReferenceDifferentManifestItemId = item(
                "00000000-0000-0000-0000-000000000022",
                EvidenceSourceModule.DATAQUALITYTRUST,
                EvidenceReferenceType.QUALITY_ASSESSMENT,
                "quality-1",
                "QUALITY_POLICY_V1",
                "1111111111111111111111111111111111111111111111111111111111111111");

        assertThat(hasher.hash(List.of(sameReferenceDifferentManifestItemId)))
                .isEqualTo(hasher.hash(List.of(original)));
        assertThat(original.id()).isNotEqualTo(sameReferenceDifferentManifestItemId.id());
    }

    private EvidenceManifestItem item(
            String itemId,
            EvidenceSourceModule sourceModule,
            EvidenceReferenceType referenceType,
            String referenceId,
            String referenceVersion,
            String contentHash) {
        return new EvidenceManifestItem(
                EvidenceManifestItemId.of(UUID.fromString(itemId)),
                sourceModule,
                referenceType,
                EvidenceReferenceId.of(referenceId),
                EvidenceReferenceVersion.ofNullable(referenceVersion),
                EvidenceContentHash.of(contentHash),
                CAPTURED_AT);
    }
}
