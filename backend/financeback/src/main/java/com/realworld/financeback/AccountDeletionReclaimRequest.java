package com.realworld.financeback;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record AccountDeletionReclaimRequest(
        @NotBlank String bankId,
        @NotNull UUID userUuid,
        @NotNull UUID createdByUserUuid
) {
}
