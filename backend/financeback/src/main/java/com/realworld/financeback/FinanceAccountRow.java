package com.realworld.financeback;

import java.util.UUID;

record FinanceAccountRow(
        UUID id,
        String bankId,
        UUID ownerUuid,
        String accountType,
        long balanceUnits,
        boolean allowNegativeBalance
) {
}
