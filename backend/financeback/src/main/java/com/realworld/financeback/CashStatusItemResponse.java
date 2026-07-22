package com.realworld.financeback;

import java.util.UUID;

public record CashStatusItemResponse(
        String cashCode,
        UUID cashNoteId,
        long amountUnits,
        long remainingUnits,
        String status
) {
}
