package com.coldtrack.modules.shipmentcustody.presentation.api;

import com.coldtrack.modules.shipmentcustody.application.ShipmentService;
import com.coldtrack.modules.shipmentcustody.application.ShipmentView;
import com.coldtrack.platform.auth.AuthenticatedUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/shipments")
public class ShipmentController {

    private final ShipmentService shipmentService;

    public ShipmentController(ShipmentService shipmentService) {
        this.shipmentService = shipmentService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ShipmentView create(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody CreateShipmentRequest request) {
        return shipmentService.create(
                user.tenantId(),
                user.userId(),
                request.trackingReference(),
                request.origin(),
                request.destination(),
                request.startingParticipantId(),
                request.custodyStartedAt());
    }

    @PostMapping("/{id}/custody-transfers")
    public ShipmentView transferCustody(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID id,
            @Valid @RequestBody TransferCustodyRequest request) {
        return shipmentService.transferCustody(
                user.tenantId(),
                user.userId(),
                id,
                request.toParticipantId(),
                request.transferredAt());
    }

    @PostMapping("/{id}/complete")
    public ShipmentView complete(
            @AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID id,
            @RequestBody(required = false) CompleteShipmentRequest request) {
        return shipmentService.complete(
                user.tenantId(),
                user.userId(),
                id,
                request == null ? null : request.completedAt());
    }

    @GetMapping
    public List<ShipmentView> list(@AuthenticationPrincipal AuthenticatedUser user) {
        return shipmentService.list(user.tenantId());
    }

    @GetMapping("/{id}")
    public ShipmentView get(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id) {
        return shipmentService.get(user.tenantId(), id);
    }

    public record CreateShipmentRequest(
            @NotBlank String trackingReference,
            @NotBlank String origin,
            @NotBlank String destination,
            @NotNull UUID startingParticipantId,
            Instant custodyStartedAt) {
    }

    public record TransferCustodyRequest(
            @NotNull UUID toParticipantId,
            Instant transferredAt) {
    }

    public record CompleteShipmentRequest(Instant completedAt) {
    }
}
