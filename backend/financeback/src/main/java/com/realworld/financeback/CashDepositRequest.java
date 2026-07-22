package com.realworld.financeback;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record CashDepositRequest(
        @NotBlank String bankId,
        @NotBlank String cashCode,
        @NotNull UUID ownerUuid,
        UUID createdByUserUuid
) {
}
