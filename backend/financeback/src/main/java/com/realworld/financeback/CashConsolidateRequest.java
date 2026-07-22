package com.realworld.financeback;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Positive;
import java.util.List;
import java.util.UUID;

public record CashConsolidateRequest(
        @NotBlank String bankId,
        @NotEmpty List<@NotBlank String> cashCodes,
        @Positive long amountUnits,
        UUID createdByUserUuid
) {
}
