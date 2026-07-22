package com.realworld.financeback;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/transfers")
public class InternalTransferController {
    private final InternalTokenGuard tokenGuard;
    private final LedgerTransactionService ledgerTransactionService;

    public InternalTransferController(
            InternalTokenGuard tokenGuard,
            LedgerTransactionService ledgerTransactionService
    ) {
        this.tokenGuard = tokenGuard;
        this.ledgerTransactionService = ledgerTransactionService;
    }

    @PostMapping
    public TransferCreateResponse create(
            @RequestHeader(value = InternalTokenGuard.HEADER, required = false) String token,
            @Valid @RequestBody TransferCreateRequest request
    ) {
        tokenGuard.requireValid(token);
        LedgerTransactionResult result = ledgerTransactionService.executeLedgerTransaction(
                request.bankId(),
                "transfer",
                request.reason(),
                request.createdByUserUuid(),
                List.of(
                        new LedgerLeg(request.fromAccountId(), LedgerDirection.DEBIT, request.amountUnits()),
                        new LedgerLeg(request.toAccountId(), LedgerDirection.CREDIT, request.amountUnits())
                )
        );

        return new TransferCreateResponse(
                result.transactionId(),
                request.fromAccountId(),
                ledgerTransactionService.balanceOf(request.fromAccountId()),
                request.toAccountId(),
                ledgerTransactionService.balanceOf(request.toAccountId())
        );
    }
}
