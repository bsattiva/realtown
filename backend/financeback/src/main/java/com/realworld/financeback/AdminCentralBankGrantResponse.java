package com.realworld.financeback;

import java.util.UUID;

public record AdminCentralBankGrantResponse(
        UUID transactionId,
        UUID centralBankAccountId,
        long centralBankBalanceUnits,
        UUID userAccountId,
        long userBalanceUnits,
        UUID userUuid,
        long amountUnits
) {
}
