package com.coldtrack.modules.observationsinspections.presentation.api;

import com.coldtrack.modules.observationsinspections.application.ImportCsvObservationsService;
import com.coldtrack.modules.observationsinspections.application.ObservationImportQueryService;
import com.coldtrack.modules.observationsinspections.application.ObservationImportView;
import com.coldtrack.modules.observationsinspections.application.ObservationTimelinePage;
import com.coldtrack.modules.observationsinspections.application.ObservationTimelineService;
import com.coldtrack.platform.auth.AuthenticatedUser;
import com.coldtrack.platform.idempotency.CommandIdempotencyService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.io.IOException;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@Validated
@RequestMapping("/api/shipments/{id}")
public class ObservationController {

    private static final int DEFAULT_PAGE = 0;
    private static final int DEFAULT_PAGE_SIZE = 100;
    private static final int MAX_PAGE_SIZE = 200;

    private final ImportCsvObservationsService importCsvObservationsService;
    private final ObservationTimelineService observationTimelineService;
    private final ObservationImportQueryService observationImportQueryService;

    public ObservationController(
            ImportCsvObservationsService importCsvObservationsService,
            ObservationTimelineService observationTimelineService,
            ObservationImportQueryService observationImportQueryService) {
        this.importCsvObservationsService = importCsvObservationsService;
        this.observationTimelineService = observationTimelineService;
        this.observationImportQueryService = observationImportQueryService;
    }

    @PostMapping(value = "/observations/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ObservationImportView> importCsvObservations(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable("id") UUID shipmentId,
            @RequestHeader("Idempotency-Key") @NotBlank String idempotencyKey,
            @RequestPart("file") @NotNull MultipartFile file) {
        ImportCsvObservationsRequest request = new ImportCsvObservationsRequest(shipmentId, idempotencyKey, file);
        CommandIdempotencyService.ExecutionResult<ObservationImportView> result =
                importCsvObservationsService.importCsvObservations(
                        user.tenantId(),
                        user.userId(),
                        request.shipmentId(),
                        request.idempotencyKey(),
                        bytes(request.file()));
        return ResponseEntity
                .status(result.replayed() ? HttpStatus.OK : HttpStatus.CREATED)
                .body(result.response());
    }

    @GetMapping("/observations")
    public ObservationTimelinePage observations(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable("id") UUID shipmentId,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(defaultValue = "" + DEFAULT_PAGE) @Min(0) int page,
            @RequestParam(defaultValue = "" + DEFAULT_PAGE_SIZE) @Min(1) @Max(MAX_PAGE_SIZE) int size) {
        ObservationTimelineRequest request = new ObservationTimelineRequest(shipmentId, from, to, page, size);
        return observationTimelineService.listObservations(
                user.tenantId(),
                request.shipmentId(),
                request.from(),
                request.to(),
                request.page(),
                request.size());
    }

    @GetMapping("/observations/imports/{batchId}")
    public ObservationImportView importStatus(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable("id") UUID shipmentId,
            @PathVariable UUID batchId,
            @RequestParam(defaultValue = "" + DEFAULT_PAGE) @Min(0) int page,
            @RequestParam(defaultValue = "" + DEFAULT_PAGE_SIZE) @Min(1) @Max(MAX_PAGE_SIZE) int size) {
        ObservationImportStatusRequest request =
                new ObservationImportStatusRequest(shipmentId, batchId, page, size);
        return observationImportQueryService.getImport(
                user.tenantId(),
                request.shipmentId(),
                request.batchId(),
                request.page(),
                request.size());
    }

    private byte[] bytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException exception) {
            throw new IllegalArgumentException("Observation CSV file could not be read", exception);
        }
    }

    public record ImportCsvObservationsRequest(
            @NotNull UUID shipmentId,
            @NotBlank String idempotencyKey,
            @NotNull MultipartFile file) {
    }

    public record ObservationTimelineRequest(
            @NotNull UUID shipmentId,
            Instant from,
            Instant to,
            @Min(0) int page,
            @Min(1) @Max(MAX_PAGE_SIZE) int size) {
    }

    public record ObservationImportStatusRequest(
            @NotNull UUID shipmentId,
            @NotNull UUID batchId,
            @Min(0) int page,
            @Min(1) @Max(MAX_PAGE_SIZE) int size) {
    }
}
