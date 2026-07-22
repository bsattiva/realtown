package com.realworld.financeback;

import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/emission-requests")
public class InternalEmissionController {
    private final InternalTokenGuard tokenGuard;
    private final EmissionService emissionService;

    public InternalEmissionController(InternalTokenGuard tokenGuard, EmissionService emissionService) {
        this.tokenGuard = tokenGuard;
        this.emissionService = emissionService;
    }

    @PostMapping
    public EmissionRequestCreateResponse create(
            @RequestHeader(value = InternalTokenGuard.HEADER, required = false) String token,
            @Valid @RequestBody EmissionRequestCreateRequest request
    ) {
        tokenGuard.requireValid(token);
        return emissionService.createRequest(request);
    }

    @PostMapping("/{requestId}/cancel")
    public EmissionCancelResponse cancel(
            @RequestHeader(value = InternalTokenGuard.HEADER, required = false) String internalToken,
            @PathVariable UUID requestId,
            @Valid @RequestBody EmissionCancelRequest request
    ) {
        tokenGuard.requireValid(internalToken);
        return emissionService.cancelRequest(requestId, request.token());
    }
}
