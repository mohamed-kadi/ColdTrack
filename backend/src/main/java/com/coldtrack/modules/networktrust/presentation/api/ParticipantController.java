package com.coldtrack.modules.networktrust.presentation.api;

import com.coldtrack.modules.networktrust.application.ParticipantService;
import com.coldtrack.modules.networktrust.application.ParticipantView;
import com.coldtrack.modules.networktrust.domain.ParticipantRole;
import com.coldtrack.platform.auth.AuthenticatedUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/participants")
public class ParticipantController {

    private final ParticipantService participantService;

    public ParticipantController(ParticipantService participantService) {
        this.participantService = participantService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ParticipantView onboard(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody OnboardParticipantRequest request) {
        return participantService.onboard(user.tenantId(), user.userId(), request.name(), request.role());
    }

    @GetMapping
    public List<ParticipantView> list(@AuthenticationPrincipal AuthenticatedUser user) {
        return participantService.list(user.tenantId());
    }

    public record OnboardParticipantRequest(
            @NotBlank String name,
            @NotNull ParticipantRole role) {
    }
}
