package com.coldtrack.modules.contractscompliance.application;

import com.coldtrack.modules.contractscompliance.domain.ContractSnapshot;
import com.coldtrack.modules.contractscompliance.domain.ContractSnapshotId;
import com.coldtrack.modules.contractscompliance.domain.ContractSnapshotRepository;
import com.coldtrack.modules.contractscompliance.domain.ContractSnapshotTerm;
import com.coldtrack.shared.contracts.ContractSnapshotQueryContract;
import com.coldtrack.shared.contracts.ContractSnapshotSnapshot;
import com.coldtrack.shared.contracts.ContractSnapshotTermSnapshot;
import com.coldtrack.shared.contracts.ShipmentQueryContract;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ContractSnapshotQueryService implements ContractSnapshotQueryContract {

    private static final int MAX_PAGE_SIZE = 100;

    private final ContractSnapshotRepository contractSnapshotRepository;
    private final ShipmentQueryContract shipmentQueryContract;

    public ContractSnapshotQueryService(
            ContractSnapshotRepository contractSnapshotRepository,
            ShipmentQueryContract shipmentQueryContract) {
        this.contractSnapshotRepository = contractSnapshotRepository;
        this.shipmentQueryContract = shipmentQueryContract;
    }

    @Transactional(readOnly = true)
    public ContractSnapshotView getSnapshot(UUID tenantId, UUID shipmentId, UUID snapshotId) {
        requireShipment(tenantId, shipmentId);
        return contractSnapshotRepository.readById(tenantId, ContractSnapshotId.of(snapshotId))
                .filter(snapshot -> snapshot.shipmentId().equals(shipmentId))
                .map(ContractSnapshotView::from)
                .orElseThrow(() -> new NoSuchElementException("Contract snapshot not found"));
    }

    @Transactional(readOnly = true)
    public ContractSnapshotPage listSnapshots(UUID tenantId, UUID shipmentId, int page, int size) {
        requireShipment(tenantId, shipmentId);
        PageWindow window = pageWindow(page, size);
        List<ContractSnapshot> snapshots = contractSnapshotRepository.readByShipment(
                tenantId,
                shipmentId,
                window.offset(),
                window.limit() + 1);
        boolean hasNext = snapshots.size() > window.limit();
        List<ContractSnapshotView> views = snapshots.stream()
                .limit(window.limit())
                .map(ContractSnapshotView::from)
                .toList();
        return new ContractSnapshotPage(shipmentId, page, size, hasNext, views);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ContractSnapshotSnapshot> getContractSnapshot(UUID tenantId, UUID snapshotId) {
        if (tenantId == null || snapshotId == null) {
            return Optional.empty();
        }
        return contractSnapshotRepository.readById(tenantId, ContractSnapshotId.of(snapshotId))
                .map(this::toSnapshot);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ContractSnapshotSnapshot> getLatestContractSnapshot(UUID tenantId, UUID shipmentId) {
        if (tenantId == null || shipmentId == null) {
            return Optional.empty();
        }
        return contractSnapshotRepository.readLatestForShipment(tenantId, shipmentId)
                .map(this::toSnapshot);
    }

    private ContractSnapshotSnapshot toSnapshot(ContractSnapshot snapshot) {
        return new ContractSnapshotSnapshot(
                snapshot.id().value(),
                snapshot.tenantId(),
                snapshot.shipmentId(),
                snapshot.version().value(),
                snapshot.supersededSnapshotId() == null ? null : snapshot.supersededSnapshotId().value(),
                snapshot.actorId(),
                snapshot.capturedAt(),
                snapshot.terms().stream().map(term -> toSnapshot(snapshot, term)).toList());
    }

    private ContractSnapshotTermSnapshot toSnapshot(ContractSnapshot snapshot, ContractSnapshotTerm term) {
        return new ContractSnapshotTermSnapshot(
                term.id().value(),
                snapshot.id().value(),
                term.type().name(),
                term.sourceLabel(),
                term.description(),
                term.temperatureRange() == null ? null : term.temperatureRange().minimumTemperatureCelsius(),
                term.temperatureRange() == null ? null : term.temperatureRange().maximumTemperatureCelsius(),
                term.maxExcursionDuration() == null ? null : term.maxExcursionDuration().value().toString(),
                term.responsiblePartyRule() == null ? null : term.responsiblePartyRule().partyType().name(),
                term.responsiblePartyRule() == null ? null : term.responsiblePartyRule().participantId(),
                term.handlingRequirement(),
                term.clauseReference() == null ? null : term.clauseReference().value());
    }

    private void requireShipment(UUID tenantId, UUID shipmentId) {
        if (tenantId == null) {
            throw new IllegalArgumentException("Tenant ID is required");
        }
        if (shipmentId == null || !shipmentQueryContract.exists(tenantId, shipmentId)) {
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
