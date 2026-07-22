package com.realworld.financeback;

import java.util.UUID;

public record FinanceAccountSummaryResponse(
        String bankId,
        UUID accountId,
        UUID ownerUuid,
        long balanceUnits,
        boolean residentialWelcomePackageGranted,
        long residentialWelcomePackageUnits
) {
}
