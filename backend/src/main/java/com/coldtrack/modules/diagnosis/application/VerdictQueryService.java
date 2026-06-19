package com.coldtrack.modules.diagnosis.application;

import com.coldtrack.modules.diagnosis.domain.Verdict;
import com.coldtrack.modules.diagnosis.domain.VerdictId;
import com.coldtrack.modules.diagnosis.domain.VerdictRepository;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class VerdictQueryService {

    private static final int MAX_PAGE_SIZE = 100;

    private final VerdictRepository verdictRepository;

    public VerdictQueryService(VerdictRepository verdictRepository) {
        this.verdictRepository = verdictRepository;
    }

    @Transactional(readOnly = true)
    public VerdictView getVerdict(UUID tenantId, UUID shipmentId, UUID verdictId) {
        return verdictRepository.readById(tenantId, VerdictId.of(verdictId))
                .filter(verdict -> verdict.shipmentId().equals(shipmentId))
                .map(VerdictView::from)
                .orElseThrow(() -> new NoSuchElementException("Verdict not found"));
    }

    @Transactional(readOnly = true)
    public VerdictView latestVerdict(UUID tenantId, UUID shipmentId) {
        return verdictRepository.readLatestByShipment(tenantId, shipmentId)
                .map(VerdictView::from)
                .orElseThrow(() -> new NoSuchElementException("Verdict not found"));
    }

    @Transactional(readOnly = true)
    public VerdictPage listVerdicts(UUID tenantId, UUID shipmentId, int page, int size) {
        PageWindow window = pageWindow(page, size);
        List<Verdict> verdicts = verdictRepository.readByShipment(
                tenantId,
                shipmentId,
                window.offset(),
                window.limit() + 1);
        boolean hasNext = verdicts.size() > window.limit();
        return new VerdictPage(
                shipmentId,
                page,
                size,
                hasNext,
                verdicts.stream().limit(window.limit()).map(VerdictView::from).toList());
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
