package com.coldtrack.modules.observationsinspections.application;

import com.coldtrack.shared.contracts.ObservationBatchQueryContract;
import com.coldtrack.shared.contracts.ObservationBatchSnapshot;
import com.coldtrack.shared.contracts.ShipmentQueryContract;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ObservationImportQueryService implements ObservationBatchQueryContract {

    private static final int MAX_PAGE_SIZE = 200;

    private final ObservationImportQuery observationImportQuery;
    private final ShipmentQueryContract shipmentQueryContract;

    public ObservationImportQueryService(
            ObservationImportQuery observationImportQuery,
            ShipmentQueryContract shipmentQueryContract) {
        this.observationImportQuery = observationImportQuery;
        this.shipmentQueryContract = shipmentQueryContract;
    }

    public ObservationImportView getImport(
            UUID tenantId,
            UUID shipmentId,
            UUID batchId,
            int page,
            int size) {
        requireShipment(tenantId, shipmentId);
        PageWindow window = pageWindow(page, size);
        return observationImportQuery.readImport(tenantId, shipmentId, batchId, window.offset(), window.limit())
                .orElseThrow(() -> new NoSuchElementException("Observation import batch not found"));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ObservationBatchSnapshot> getBatch(UUID tenantId, UUID batchId) {
        if (tenantId == null || batchId == null) {
            return Optional.empty();
        }
        return observationImportQuery.readBatchSnapshot(tenantId, batchId);
    }

    private void requireShipment(UUID tenantId, UUID shipmentId) {
        if (!shipmentQueryContract.exists(tenantId, shipmentId)) {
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
