package com.coldtrack.modules.observationsinspections.application;

import com.coldtrack.shared.contracts.ObservationEvidenceItem;
import com.coldtrack.shared.contracts.ObservationEvidenceQueryContract;
import com.coldtrack.shared.contracts.ObservationEvidenceSnapshot;
import com.coldtrack.shared.contracts.ShipmentQueryContract;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ObservationTimelineService implements ObservationEvidenceQueryContract {

    private static final int MAX_PAGE_SIZE = 200;

    private final ObservationTimelineQuery observationTimelineQuery;
    private final ShipmentQueryContract shipmentQueryContract;

    public ObservationTimelineService(
            ObservationTimelineQuery observationTimelineQuery,
            ShipmentQueryContract shipmentQueryContract) {
        this.observationTimelineQuery = observationTimelineQuery;
        this.shipmentQueryContract = shipmentQueryContract;
    }

    public ObservationTimelinePage listObservations(
            UUID tenantId,
            UUID shipmentId,
            Instant from,
            Instant to,
            int page,
            int size) {
        if (!shipmentQueryContract.exists(tenantId, shipmentId)) {
            throw new NoSuchElementException("Shipment not found");
        }
        if (from != null && to != null && from.isAfter(to)) {
            throw new IllegalArgumentException("Observation range start cannot be after range end");
        }
        PageWindow window = pageWindow(page, size);
        return observationTimelineQuery.readByShipment(tenantId, shipmentId, from, to, window.offset(), window.limit());
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ObservationEvidenceSnapshot> getObservationEvidence(
            UUID tenantId,
            UUID shipmentId,
            Instant fromInclusive,
            Instant toExclusive) {
        if (tenantId == null || shipmentId == null) {
            return Optional.empty();
        }
        if (!shipmentQueryContract.exists(tenantId, shipmentId)) {
            return Optional.empty();
        }
        if (fromInclusive != null && toExclusive != null && fromInclusive.isAfter(toExclusive)) {
            throw new IllegalArgumentException("Observation evidence range start cannot be after range end");
        }

        List<ObservationView> observations = readAllObservations(tenantId, shipmentId, fromInclusive, toExclusive);
        if (observations.isEmpty()) {
            return Optional.empty();
        }

        List<UUID> importBatchIds = observations.stream()
                .map(ObservationView::batchId)
                .distinct()
                .sorted()
                .toList();
        return Optional.of(new ObservationEvidenceSnapshot(
                tenantId,
                shipmentId,
                Instant.now(),
                importBatchIds,
                observations.stream()
                        .sorted(Comparator.comparing(ObservationView::occurredAt)
                                .thenComparing(ObservationView::observationId))
                        .map(this::toEvidenceItem)
                        .toList()));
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

    private List<ObservationView> readAllObservations(
            UUID tenantId,
            UUID shipmentId,
            Instant fromInclusive,
            Instant toExclusive) {
        List<ObservationView> observations = new ArrayList<>();
        int offset = 0;
        while (true) {
            ObservationTimelinePage page = observationTimelineQuery.readByShipment(
                    tenantId,
                    shipmentId,
                    fromInclusive,
                    toExclusive,
                    offset,
                    MAX_PAGE_SIZE);
            observations.addAll(page.observations());
            if (!page.hasNext() || page.observations().isEmpty()) {
                break;
            }
            offset += page.observations().size();
        }
        return observations;
    }

    private ObservationEvidenceItem toEvidenceItem(ObservationView view) {
        return new ObservationEvidenceItem(
                view.observationId(),
                view.batchId(),
                view.importRowId(),
                view.type(),
                view.temperatureCelsius(),
                view.source(),
                view.sourceReference(),
                view.occurredAt(),
                view.recordedAt());
    }
}
