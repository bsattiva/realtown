package com.realworld.financeback;

import java.util.UUID;

public record TransferCreateResponse(
        UUID transactionId,
        UUID fromAccountId,
        long fromBalanceUnits,
        UUID toAccountId,
        long toBalanceUnits
) {
}
