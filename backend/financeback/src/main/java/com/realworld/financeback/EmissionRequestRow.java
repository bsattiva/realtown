package com.realworld.financeback;

import java.time.OffsetDateTime;
import java.util.UUID;

public record EmissionRequestRow(
        UUID id,
        long amount,
        String status,
        long requestedByUserId,
        UUID requestedByUserUuid,
        String requestedByEmail,
        OffsetDateTime executeAfter
) {
}
