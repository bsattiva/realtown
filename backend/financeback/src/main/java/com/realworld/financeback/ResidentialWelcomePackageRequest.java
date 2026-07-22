package com.realworld.financeback;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record ResidentialWelcomePackageRequest(
        @NotBlank String bankId,
        @NotNull UUID userUuid,
        UUID createdByUserUuid
) {
}
