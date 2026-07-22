package com.realworld.financeback;

import java.util.List;
import java.util.UUID;

public record CashConsolidateResponse(
        UUID transactionId,
        UUID cashNoteId,
        String cashCode,
        String cashCodeBarcodePng,
        long amountUnits,
        UUID changeCashNoteId,
        String changeCashCode,
        String changeCashCodeBarcodePng,
        long changeUnits,
        List<UUID> spentCashNoteIds
) {
}
