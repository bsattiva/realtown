package com.realworld.financeback;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/cash")
public class InternalCashController {
    private final InternalTokenGuard tokenGuard;
    private final CashService cashService;

    public InternalCashController(InternalTokenGuard tokenGuard, CashService cashService) {
        this.tokenGuard = tokenGuard;
        this.cashService = cashService;
    }

    @PostMapping
    public CashCreateResponse create(
            @RequestHeader(value = InternalTokenGuard.HEADER, required = false) String token,
            @Valid @RequestBody CashCreateRequest request
    ) {
        tokenGuard.requireValid(token);
        return cashService.createCash(request);
    }

    @PostMapping("/claim")
    public CashClaimResponse claim(
            @RequestHeader(value = InternalTokenGuard.HEADER, required = false) String token,
            @Valid @RequestBody CashClaimRequest request
    ) {
        tokenGuard.requireValid(token);
        return cashService.claimCash(request);
    }

    @PostMapping("/deposit")
    public CashDepositResponse deposit(
            @RequestHeader(value = InternalTokenGuard.HEADER, required = false) String token,
            @Valid @RequestBody CashDepositRequest request
    ) {
        tokenGuard.requireValid(token);
        return cashService.depositCash(request);
    }

    @PostMapping("/consolidate")
    public CashConsolidateResponse consolidate(
            @RequestHeader(value = InternalTokenGuard.HEADER, required = false) String token,
            @Valid @RequestBody CashConsolidateRequest request
    ) {
        tokenGuard.requireValid(token);
        return cashService.consolidateCash(request);
    }

    @PostMapping("/status")
    public CashStatusResponse status(
            @RequestHeader(value = InternalTokenGuard.HEADER, required = false) String token,
            @Valid @RequestBody CashStatusRequest request
    ) {
        tokenGuard.requireValid(token);
        return cashService.cashStatus(request);
    }
}
