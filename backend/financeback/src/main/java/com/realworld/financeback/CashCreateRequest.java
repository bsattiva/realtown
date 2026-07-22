package com.realworld.financeback;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.UUID;

public record CashCreateRequest(
        @NotBlank String bankId,
        @NotNull UUID ownerUuid,
        @Positive long amountUnits,
        UUID createdByUserUuid
) {
}
