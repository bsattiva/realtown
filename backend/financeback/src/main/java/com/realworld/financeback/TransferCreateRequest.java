package com.realworld.financeback;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.UUID;

public record TransferCreateRequest(
        @NotBlank String bankId,
        @NotNull UUID fromAccountId,
        @NotNull UUID toAccountId,
        @Positive long amountUnits,
        @NotBlank String reason,
        UUID createdByUserUuid
) {
}
