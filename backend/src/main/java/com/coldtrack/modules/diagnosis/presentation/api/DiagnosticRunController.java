package com.coldtrack.modules.diagnosis.presentation.api;

import com.coldtrack.modules.diagnosis.application.DiagnosticRunPage;
import com.coldtrack.modules.diagnosis.application.DiagnosticRunQueryService;
import com.coldtrack.modules.diagnosis.application.DiagnosticRunView;
import com.coldtrack.modules.diagnosis.application.RunDiagnosisService;
import com.coldtrack.platform.auth.AuthenticatedUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequestMapping("/api/shipments/{id}/diagnostic-runs")
public class DiagnosticRunController {

    private static final int DEFAULT_PAGE = 0;
    private static final int DEFAULT_PAGE_SIZE = 50;
    private static final int MAX_PAGE_SIZE = 100;

    private final RunDiagnosisService runDiagnosisService;
    private final DiagnosticRunQueryService diagnosticRunQueryService;

    public DiagnosticRunController(
            RunDiagnosisService runDiagnosisService,
            DiagnosticRunQueryService diagnosticRunQueryService) {
        this.runDiagnosisService = runDiagnosisService;
        this.diagnosticRunQueryService = diagnosticRunQueryService;
    }

    @PostMapping
    public ResponseEntity<DiagnosticRunView> runDiagnosis(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable("id") UUID shipmentId,
            @RequestBody @Valid RunDiagnosisRequest request) {
        DiagnosticRunView view = runDiagnosisService.runDiagnosis(
                user.tenantId(),
                user.userId(),
                shipmentId,
                request.evidencePackageId(),
                request.diagnosisPolicyVersion());
        return ResponseEntity.status(HttpStatus.CREATED).body(view);
    }

    @GetMapping
    public DiagnosticRunPage listRuns(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable("id") UUID shipmentId,
            @RequestParam(defaultValue = "" + DEFAULT_PAGE) @Min(0) int page,
            @RequestParam(defaultValue = "" + DEFAULT_PAGE_SIZE) @Min(1) @Max(MAX_PAGE_SIZE) int size) {
        return diagnosticRunQueryService.listRuns(user.tenantId(), shipmentId, page, size);
    }

    @GetMapping("/{runId}")
    public DiagnosticRunView getRun(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable("id") UUID shipmentId,
            @PathVariable UUID runId) {
        return diagnosticRunQueryService.getRun(user.tenantId(), shipmentId, runId);
    }

    public record RunDiagnosisRequest(
            @NotNull UUID evidencePackageId,
            String diagnosisPolicyVersion) {
    }
}
