package com.brickback.controllers.controller.validation;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;

public class RegisterRequest {
    @NotBlank
    @Getter
    private String userName;

    @NotBlank
    @Email
    @Getter
    private String email;

    @NotBlank
    @Getter
    private String password;

    @NotBlank
    @Getter
    private String firstName;

    @NotBlank
    @Getter
    private String lastName;

}