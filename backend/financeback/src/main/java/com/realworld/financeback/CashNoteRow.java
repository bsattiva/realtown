package com.realworld.financeback;

import java.util.UUID;

record CashNoteRow(
        UUID id,
        String bankId,
        UUID accountId,
        long amountUnits,
        long remainingUnits,
        String status
) {
}
