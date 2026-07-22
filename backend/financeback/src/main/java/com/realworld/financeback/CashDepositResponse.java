package com.realworld.financeback;

import java.util.UUID;

public record CashDepositResponse(
        UUID transactionId,
        UUID cashNoteId,
        long depositedUnits,
        long ownerBalanceUnits
) {
}
