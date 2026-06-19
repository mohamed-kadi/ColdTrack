package com.coldtrack.modules.diagnosis.application;

import com.coldtrack.modules.diagnosis.domain.DiagnosticRun;
import com.coldtrack.modules.diagnosis.domain.DiagnosticRunId;
import com.coldtrack.modules.diagnosis.domain.DiagnosticRunRepository;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DiagnosticRunQueryService {

    private static final int MAX_PAGE_SIZE = 100;

    private final DiagnosticRunRepository diagnosticRunRepository;

    public DiagnosticRunQueryService(DiagnosticRunRepository diagnosticRunRepository) {
        this.diagnosticRunRepository = diagnosticRunRepository;
    }

    @Transactional(readOnly = true)
    public DiagnosticRunView getRun(UUID tenantId, UUID shipmentId, UUID runId) {
        return diagnosticRunRepository.readById(tenantId, DiagnosticRunId.of(runId))
                .filter(run -> run.shipmentId().equals(shipmentId))
                .map(DiagnosticRunView::from)
                .orElseThrow(() -> new NoSuchElementException("Diagnostic run not found"));
    }

    @Transactional(readOnly = true)
    public DiagnosticRunPage listRuns(UUID tenantId, UUID shipmentId, int page, int size) {
        PageWindow window = pageWindow(page, size);
        List<DiagnosticRun> runs = diagnosticRunRepository.readByShipment(
                tenantId,
                shipmentId,
                window.offset(),
                window.limit() + 1);
        boolean hasNext = runs.size() > window.limit();
        return new DiagnosticRunPage(
                shipmentId,
                page,
                size,
                hasNext,
                runs.stream().limit(window.limit()).map(DiagnosticRunView::from).toList());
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
