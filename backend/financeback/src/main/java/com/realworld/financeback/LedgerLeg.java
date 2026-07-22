package com.realworld.financeback;

import java.util.UUID;

public record LedgerLeg(UUID accountId, LedgerDirection direction, long amountUnits) {
}
