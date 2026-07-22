package com.realworld.financeback;

import java.util.UUID;

public record CashClaimResponse(
        UUID transactionId,
        UUID cashNoteId,
        long claimedUnits,
        long sellerBalanceUnits,
        UUID changeCashNoteId,
        String changeCashCode,
        String changeCashCodeBarcodePng,
        long changeUnits
) {
}
