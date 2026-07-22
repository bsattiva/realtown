package com.realworld.financeback;

import java.time.OffsetDateTime;
import java.util.UUID;

public record EmissionCancelResponse(UUID id, String status, OffsetDateTime cancelledAt) {
}
