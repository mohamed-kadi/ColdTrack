package com.coldtrack.modules.diagnosis.presentation.api;

import com.coldtrack.modules.diagnosis.application.VerdictPage;
import com.coldtrack.modules.diagnosis.application.VerdictQueryService;
import com.coldtrack.modules.diagnosis.application.VerdictView;
import com.coldtrack.platform.auth.AuthenticatedUser;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequestMapping("/api/shipments/{id}/verdicts")
public class VerdictController {

    private static final int DEFAULT_PAGE = 0;
    private static final int DEFAULT_PAGE_SIZE = 50;
    private static final int MAX_PAGE_SIZE = 100;

    private final VerdictQueryService verdictQueryService;

    public VerdictController(VerdictQueryService verdictQueryService) {
        this.verdictQueryService = verdictQueryService;
    }

    @GetMapping
    public VerdictPage listVerdicts(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable("id") UUID shipmentId,
            @RequestParam(defaultValue = "" + DEFAULT_PAGE) @Min(0) int page,
            @RequestParam(defaultValue = "" + DEFAULT_PAGE_SIZE) @Min(1) @Max(MAX_PAGE_SIZE) int size) {
        return verdictQueryService.listVerdicts(user.tenantId(), shipmentId, page, size);
    }

    @GetMapping("/latest")
    public VerdictView latestVerdict(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable("id") UUID shipmentId) {
        return verdictQueryService.latestVerdict(user.tenantId(), shipmentId);
    }

    @GetMapping("/{verdictId}")
    public VerdictView getVerdict(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable("id") UUID shipmentId,
            @PathVariable UUID verdictId) {
        return verdictQueryService.getVerdict(user.tenantId(), shipmentId, verdictId);
    }
}
