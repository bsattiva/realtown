package com.realworld.financeback;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.UUID;

public record CashClaimRequest(
        @NotBlank String bankId,
        @NotBlank String cashCode,
        @NotNull UUID sellerOwnerUuid,
        @Positive long amountUnits,
        UUID createdByUserUuid
) {
}
