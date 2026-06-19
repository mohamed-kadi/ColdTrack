package com.coldtrack.modules.contractscompliance.presentation.api;

import com.coldtrack.modules.contractscompliance.application.ContractSnapshotPage;
import com.coldtrack.modules.contractscompliance.application.ContractSnapshotQueryService;
import com.coldtrack.modules.contractscompliance.application.ContractSnapshotView;
import com.coldtrack.modules.contractscompliance.application.CreateContractSnapshotService;
import com.coldtrack.modules.contractscompliance.application.CreateContractSnapshotService.ContractSnapshotTermCommand;
import com.coldtrack.platform.auth.AuthenticatedUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.List;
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
@RequestMapping("/api/shipments/{id}/contract-snapshots")
public class ContractSnapshotController {

    private static final int DEFAULT_PAGE = 0;
    private static final int DEFAULT_PAGE_SIZE = 50;
    private static final int MAX_PAGE_SIZE = 100;

    private final CreateContractSnapshotService createContractSnapshotService;
    private final ContractSnapshotQueryService contractSnapshotQueryService;

    public ContractSnapshotController(
            CreateContractSnapshotService createContractSnapshotService,
            ContractSnapshotQueryService contractSnapshotQueryService) {
        this.createContractSnapshotService = createContractSnapshotService;
        this.contractSnapshotQueryService = contractSnapshotQueryService;
    }

    @PostMapping
    public ResponseEntity<ContractSnapshotView> createSnapshot(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable("id") UUID shipmentId,
            @RequestBody @Valid CreateContractSnapshotRequest request) {
        ContractSnapshotView view = createContractSnapshotService.createSnapshot(
                user.tenantId(),
                user.userId(),
                shipmentId,
                request.supersededSnapshotId(),
                request.terms().stream().map(ContractSnapshotTermRequest::toCommand).toList());
        return ResponseEntity.status(HttpStatus.CREATED).body(view);
    }

    @GetMapping
    public ContractSnapshotPage listSnapshots(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable("id") UUID shipmentId,
            @RequestParam(defaultValue = "" + DEFAULT_PAGE) @Min(0) int page,
            @RequestParam(defaultValue = "" + DEFAULT_PAGE_SIZE) @Min(1) @Max(MAX_PAGE_SIZE) int size) {
        return contractSnapshotQueryService.listSnapshots(user.tenantId(), shipmentId, page, size);
    }

    @GetMapping("/{snapshotId}")
    public ContractSnapshotView getSnapshot(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable("id") UUID shipmentId,
            @PathVariable UUID snapshotId) {
        return contractSnapshotQueryService.getSnapshot(user.tenantId(), shipmentId, snapshotId);
    }

    public record CreateContractSnapshotRequest(
            UUID supersededSnapshotId,
            @NotEmpty List<@Valid ContractSnapshotTermRequest> terms) {
    }

    public record ContractSnapshotTermRequest(
            @NotNull String termType,
            @NotNull String sourceLabel,
            @NotNull String description,
            BigDecimal minimumTemperatureCelsius,
            BigDecimal maximumTemperatureCelsius,
            String maxExcursionDuration,
            String responsiblePartyType,
            UUID responsibleParticipantId,
            String handlingRequirement,
            String clauseReference) {

        private ContractSnapshotTermCommand toCommand() {
            return new ContractSnapshotTermCommand(
                    termType,
                    sourceLabel,
                    description,
                    minimumTemperatureCelsius,
                    maximumTemperatureCelsius,
                    maxExcursionDuration,
                    responsiblePartyType,
                    responsibleParticipantId,
                    handlingRequirement,
                    clauseReference);
        }
    }
}
