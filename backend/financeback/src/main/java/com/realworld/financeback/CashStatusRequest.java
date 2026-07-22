package com.realworld.financeback;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;

public record CashStatusRequest(
        @NotBlank String bankId,
        @NotEmpty List<@NotBlank String> cashCodes
) {
}
