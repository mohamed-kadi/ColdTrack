package com.coldtrack.modules.evidence.infrastructure.persistence;

import com.coldtrack.modules.evidence.domain.EvidenceContentHash;
import com.coldtrack.modules.evidence.domain.EvidenceManifestItem;
import com.coldtrack.modules.evidence.domain.EvidenceManifestItemId;
import com.coldtrack.modules.evidence.domain.EvidencePackage;
import com.coldtrack.modules.evidence.domain.EvidencePackageChecksum;
import com.coldtrack.modules.evidence.domain.EvidencePackageId;
import com.coldtrack.modules.evidence.domain.EvidencePackageRepository;
import com.coldtrack.modules.evidence.domain.EvidencePackageVersion;
import com.coldtrack.modules.evidence.domain.EvidenceReferenceId;
import com.coldtrack.modules.evidence.domain.EvidenceReferenceType;
import com.coldtrack.modules.evidence.domain.EvidenceReferenceVersion;
import com.coldtrack.modules.evidence.domain.EvidenceSourceModule;
import com.coldtrack.shared.contracts.PolicyVersionSet;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcEvidencePackageRepository implements EvidencePackageRepository {

    private final JdbcTemplate jdbcTemplate;

    public JdbcEvidencePackageRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void append(EvidencePackage evidencePackage) {
        if (evidencePackage == null) {
            throw new IllegalArgumentException("Evidence package is required");
        }

        jdbcTemplate.update(
                "INSERT INTO evidence_packages "
                        + "(package_id, tenant_id, shipment_id, version, status, contract_snapshot_id, "
                        + "contract_snapshot_version, quality_policy_version, evidence_manifest_policy_version, "
                        + "diagnosis_policy_version, manifest_checksum, manifest_item_count, actor_id, "
                        + "correlation_id, created_at, sealed_at) "
                        + "VALUES (?, ?, ?, ?, 'SEALED', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                evidencePackage.id().value(),
                evidencePackage.tenantId(),
                evidencePackage.shipmentId(),
                evidencePackage.version().value(),
                evidencePackage.contractSnapshotId(),
                evidencePackage.policyVersionSet().contractSnapshotVersion(),
                evidencePackage.policyVersionSet().qualityPolicyVersion(),
                evidencePackage.policyVersionSet().evidenceManifestPolicyVersion(),
                evidencePackage.policyVersionSet().diagnosisPolicyVersion(),
                evidencePackage.checksum().value(),
                evidencePackage.manifestItems().size(),
                evidencePackage.actorId(),
                evidencePackage.correlationId(),
                Timestamp.from(evidencePackage.sealedAt()),
                Timestamp.from(evidencePackage.sealedAt()));

        List<EvidenceManifestItem> items = evidencePackage.manifestItems();
        for (int index = 0; index < items.size(); index++) {
            appendItem(evidencePackage, items.get(index), index + 1);
        }
    }

    @Override
    public Optional<EvidencePackage> readById(UUID tenantId, EvidencePackageId packageId) {
        return jdbcTemplate.query(
                        "SELECT package_id, tenant_id, shipment_id, version, contract_snapshot_id, "
                                + "contract_snapshot_version, quality_policy_version, "
                                + "evidence_manifest_policy_version, diagnosis_policy_version, manifest_checksum, "
                                + "actor_id, correlation_id, sealed_at "
                                + "FROM evidence_packages "
                                + "WHERE tenant_id = ? AND package_id = ?",
                        (resultSet, rowNum) -> mapPackage(resultSet),
                        tenantId,
                        packageId.value())
                .stream()
                .findFirst();
    }

    @Override
    public Optional<EvidencePackage> readLatestForShipment(UUID tenantId, UUID shipmentId) {
        return jdbcTemplate.query(
                        "SELECT package_id, tenant_id, shipment_id, version, contract_snapshot_id, "
                                + "contract_snapshot_version, quality_policy_version, "
                                + "evidence_manifest_policy_version, diagnosis_policy_version, manifest_checksum, "
                                + "actor_id, correlation_id, sealed_at "
                                + "FROM evidence_packages "
                                + "WHERE tenant_id = ? AND shipment_id = ? "
                                + "ORDER BY version DESC LIMIT 1",
                        (resultSet, rowNum) -> mapPackage(resultSet),
                        tenantId,
                        shipmentId)
                .stream()
                .findFirst();
    }

    @Override
    public List<EvidencePackage> readByShipment(UUID tenantId, UUID shipmentId, int offset, int limit) {
        return jdbcTemplate.query(
                "SELECT package_id, tenant_id, shipment_id, version, contract_snapshot_id, "
                        + "contract_snapshot_version, quality_policy_version, evidence_manifest_policy_version, "
                        + "diagnosis_policy_version, manifest_checksum, actor_id, correlation_id, sealed_at "
                        + "FROM evidence_packages "
                        + "WHERE tenant_id = ? AND shipment_id = ? "
                        + "ORDER BY version DESC OFFSET ? LIMIT ?",
                (resultSet, rowNum) -> mapPackage(resultSet),
                tenantId,
                shipmentId,
                offset,
                limit);
    }

    private void appendItem(EvidencePackage evidencePackage, EvidenceManifestItem item, int canonicalOrder) {
        jdbcTemplate.update(
                "INSERT INTO evidence_manifest_items "
                        + "(manifest_item_id, tenant_id, package_id, canonical_order, canonical_key, source_module, "
                        + "reference_type, reference_id, reference_version, content_hash, captured_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                item.id().value(),
                evidencePackage.tenantId(),
                evidencePackage.id().value(),
                canonicalOrder,
                item.canonicalKey(),
                item.sourceModule().value(),
                item.referenceType().name(),
                item.referenceId().value(),
                item.referenceVersion() == null ? null : item.referenceVersion().value(),
                item.contentHash().value(),
                Timestamp.from(item.capturedAt()));
    }

    private EvidencePackage mapPackage(ResultSet resultSet) throws SQLException {
        EvidencePackageId packageId = EvidencePackageId.of(resultSet.getObject("package_id", UUID.class));
        UUID tenantId = resultSet.getObject("tenant_id", UUID.class);
        return EvidencePackage.rehydrate(
                packageId,
                tenantId,
                resultSet.getObject("shipment_id", UUID.class),
                EvidencePackageVersion.of(resultSet.getInt("version")),
                resultSet.getObject("contract_snapshot_id", UUID.class),
                new PolicyVersionSet(
                        resultSet.getInt("contract_snapshot_version"),
                        resultSet.getString("quality_policy_version"),
                        resultSet.getString("evidence_manifest_policy_version"),
                        resultSet.getString("diagnosis_policy_version")),
                EvidencePackageChecksum.of(resultSet.getString("manifest_checksum")),
                resultSet.getObject("actor_id", UUID.class),
                resultSet.getObject("correlation_id", UUID.class),
                resultSet.getTimestamp("sealed_at").toInstant(),
                readItems(tenantId, packageId));
    }

    private List<EvidenceManifestItem> readItems(UUID tenantId, EvidencePackageId packageId) {
        return jdbcTemplate.query(
                "SELECT manifest_item_id, source_module, reference_type, reference_id, reference_version, "
                        + "content_hash, captured_at "
                        + "FROM evidence_manifest_items "
                        + "WHERE tenant_id = ? AND package_id = ? "
                        + "ORDER BY canonical_order ASC",
                (resultSet, rowNum) -> mapItem(resultSet),
                tenantId,
                packageId.value());
    }

    private EvidenceManifestItem mapItem(ResultSet resultSet) throws SQLException {
        return new EvidenceManifestItem(
                EvidenceManifestItemId.of(resultSet.getObject("manifest_item_id", UUID.class)),
                sourceModule(resultSet.getString("source_module")),
                EvidenceReferenceType.valueOf(resultSet.getString("reference_type")),
                EvidenceReferenceId.of(resultSet.getString("reference_id")),
                EvidenceReferenceVersion.ofNullable(resultSet.getString("reference_version")),
                EvidenceContentHash.of(resultSet.getString("content_hash")),
                resultSet.getTimestamp("captured_at").toInstant());
    }

    private EvidenceSourceModule sourceModule(String value) {
        return EvidenceSourceModule.valueOf(value.toUpperCase(Locale.ROOT));
    }
}
