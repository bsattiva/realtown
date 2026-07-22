package com.realworld.financeback;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.UUID;

public record AdminCentralBankGrantRequest(
        @NotBlank String bankId,
        @NotNull UUID userUuid,
        @Positive long amountUnits,
        UUID createdByUserUuid
) {
}
