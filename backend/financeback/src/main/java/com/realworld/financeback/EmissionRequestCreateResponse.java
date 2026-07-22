package com.realworld.financeback;

import java.time.OffsetDateTime;
import java.util.UUID;

public record EmissionRequestCreateResponse(
        UUID id,
        long amount,
        String status,
        OffsetDateTime executeAfter,
        String cancelUrl
) {
}
