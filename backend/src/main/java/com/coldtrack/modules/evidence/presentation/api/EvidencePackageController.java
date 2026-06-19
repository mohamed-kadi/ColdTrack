package com.coldtrack.modules.evidence.presentation.api;

import com.coldtrack.modules.evidence.application.CreateEvidencePackageService;
import com.coldtrack.modules.evidence.application.EvidencePackagePage;
import com.coldtrack.modules.evidence.application.EvidencePackageQueryService;
import com.coldtrack.modules.evidence.application.EvidencePackageView;
import com.coldtrack.platform.auth.AuthenticatedUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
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
@RequestMapping("/api/shipments/{id}/evidence-packages")
public class EvidencePackageController {

    private static final int DEFAULT_PAGE = 0;
    private static final int DEFAULT_PAGE_SIZE = 50;
    private static final int MAX_PAGE_SIZE = 100;

    private final CreateEvidencePackageService createEvidencePackageService;
    private final EvidencePackageQueryService evidencePackageQueryService;

    public EvidencePackageController(
            CreateEvidencePackageService createEvidencePackageService,
            EvidencePackageQueryService evidencePackageQueryService) {
        this.createEvidencePackageService = createEvidencePackageService;
        this.evidencePackageQueryService = evidencePackageQueryService;
    }

    @PostMapping
    public ResponseEntity<EvidencePackageView> createPackage(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable("id") UUID shipmentId,
            @RequestBody @Valid CreateEvidencePackageRequest request) {
        EvidencePackageView view = createEvidencePackageService.createEvidencePackage(
                user.tenantId(),
                user.userId(),
                shipmentId,
                request.contractSnapshotId(),
                request.diagnosisPolicyVersion(),
                request.from(),
                request.to());
        return ResponseEntity.status(HttpStatus.CREATED).body(view);
    }

    @GetMapping
    public EvidencePackagePage listPackages(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable("id") UUID shipmentId,
            @RequestParam(defaultValue = "" + DEFAULT_PAGE) @Min(0) int page,
            @RequestParam(defaultValue = "" + DEFAULT_PAGE_SIZE) @Min(1) @Max(MAX_PAGE_SIZE) int size) {
        return evidencePackageQueryService.listPackages(user.tenantId(), shipmentId, page, size);
    }

    @GetMapping("/{packageId}")
    public EvidencePackageView getPackage(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable("id") UUID shipmentId,
            @PathVariable UUID packageId) {
        return evidencePackageQueryService.getPackage(user.tenantId(), shipmentId, packageId);
    }

    public record CreateEvidencePackageRequest(
            @NotNull UUID contractSnapshotId,
            String diagnosisPolicyVersion,
            Instant from,
            Instant to) {
    }
}
