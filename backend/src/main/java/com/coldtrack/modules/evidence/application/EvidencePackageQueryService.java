package com.coldtrack.modules.evidence.application;

import com.coldtrack.modules.evidence.domain.EvidenceManifestItem;
import com.coldtrack.modules.evidence.domain.EvidencePackage;
import com.coldtrack.modules.evidence.domain.EvidencePackageId;
import com.coldtrack.modules.evidence.domain.EvidencePackageRepository;
import com.coldtrack.shared.contracts.EvidenceManifestItemSnapshot;
import com.coldtrack.shared.contracts.EvidencePackageQueryContract;
import com.coldtrack.shared.contracts.EvidencePackageSnapshot;
import com.coldtrack.shared.contracts.ShipmentEvidenceQueryContract;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EvidencePackageQueryService implements EvidencePackageQueryContract {

    private static final int MAX_PAGE_SIZE = 100;

    private final EvidencePackageRepository evidencePackageRepository;
    private final ShipmentEvidenceQueryContract shipmentEvidenceQueryContract;

    public EvidencePackageQueryService(
            EvidencePackageRepository evidencePackageRepository,
            ShipmentEvidenceQueryContract shipmentEvidenceQueryContract) {
        this.evidencePackageRepository = evidencePackageRepository;
        this.shipmentEvidenceQueryContract = shipmentEvidenceQueryContract;
    }

    @Transactional(readOnly = true)
    public EvidencePackageView getPackage(UUID tenantId, UUID shipmentId, UUID packageId) {
        requireShipment(tenantId, shipmentId);
        return evidencePackageRepository.readById(tenantId, EvidencePackageId.of(packageId))
                .filter(evidencePackage -> evidencePackage.shipmentId().equals(shipmentId))
                .map(EvidencePackageView::from)
                .orElseThrow(() -> new NoSuchElementException("Evidence package not found"));
    }

    @Transactional(readOnly = true)
    public EvidencePackagePage listPackages(UUID tenantId, UUID shipmentId, int page, int size) {
        requireShipment(tenantId, shipmentId);
        PageWindow window = pageWindow(page, size);
        List<EvidencePackage> packages = evidencePackageRepository.readByShipment(
                tenantId,
                shipmentId,
                window.offset(),
                window.limit() + 1);
        boolean hasNext = packages.size() > window.limit();
        return new EvidencePackagePage(
                shipmentId,
                page,
                size,
                hasNext,
                packages.stream().limit(window.limit()).map(EvidencePackageView::from).toList());
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<EvidencePackageSnapshot> getEvidencePackage(UUID tenantId, UUID packageId) {
        if (tenantId == null || packageId == null) {
            return Optional.empty();
        }
        return evidencePackageRepository.readById(tenantId, EvidencePackageId.of(packageId))
                .map(this::toSnapshot);
    }

    private EvidencePackageSnapshot toSnapshot(EvidencePackage evidencePackage) {
        return new EvidencePackageSnapshot(
                evidencePackage.id().value(),
                evidencePackage.tenantId(),
                evidencePackage.shipmentId(),
                evidencePackage.version().value(),
                evidencePackage.contractSnapshotId(),
                evidencePackage.policyVersionSet(),
                evidencePackage.checksum().value(),
                evidencePackage.manifestItems().size(),
                evidencePackage.sealedAt(),
                IntStream.range(0, evidencePackage.manifestItems().size())
                        .mapToObj(index -> toSnapshot(evidencePackage, evidencePackage.manifestItems().get(index), index + 1))
                        .toList());
    }

    private EvidenceManifestItemSnapshot toSnapshot(
            EvidencePackage evidencePackage,
            EvidenceManifestItem item,
            int canonicalOrder) {
        return new EvidenceManifestItemSnapshot(
                item.id().value(),
                evidencePackage.id().value(),
                canonicalOrder,
                item.canonicalKey(),
                item.sourceModule().value(),
                item.referenceType().name(),
                item.referenceId().value(),
                item.referenceVersion() == null ? null : item.referenceVersion().value(),
                item.contentHash().value(),
                item.capturedAt());
    }

    private void requireShipment(UUID tenantId, UUID shipmentId) {
        if (tenantId == null) {
            throw new IllegalArgumentException("Tenant ID is required");
        }
        if (shipmentId == null || shipmentEvidenceQueryContract.getShipmentEvidence(tenantId, shipmentId).isEmpty()) {
            throw new NoSuchElementException("Shipment not found");
        }
    }

    private PageWindow pageWindow(int page, int size) {
        if (page < 0) {
            throw new IllegalArgumentException("Page must be zero or greater");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("Page size must be between 1 and " + MAX_PAGE_SIZE);
        }
        return new PageWindow(page * size, size);
    }

    private record PageWindow(int offset, int limit) {
    }
}
