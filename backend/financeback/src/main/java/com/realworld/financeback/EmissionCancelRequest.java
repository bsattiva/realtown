package com.realworld.financeback;

import jakarta.validation.constraints.NotBlank;

public record EmissionCancelRequest(@NotBlank String token) {
}
