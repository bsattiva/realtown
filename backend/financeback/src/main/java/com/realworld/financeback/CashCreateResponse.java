package com.realworld.financeback;

import java.util.UUID;

public record CashCreateResponse(
        UUID cashNoteId,
        String cashCode,
        String cashCodeBarcodePng,
        long amountUnits,
        long remainingUnits,
        UUID transactionId,
        long ownerBalanceUnits
) {
}
