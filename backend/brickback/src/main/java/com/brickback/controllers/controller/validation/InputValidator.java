package com.brickback.controllers.controller.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.util.regex.Pattern;

public class InputValidator implements ConstraintValidator<ValidInput, String> {

    private String type;

    @Override
    public void initialize(ValidInput constraintAnnotation) {
        this.type = constraintAnnotation.type();
    }

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null || value.isBlank()) {
            return false;
        }

        return switch (type.toLowerCase()) {
            case "email" ->
                    Pattern.matches("^[A-Za-z0-9+_.-]+@(.+)$", value);
            case "password" ->
                    Pattern.matches("^(?=.*[A-Za-z])(?=.*\\d)[A-Za-z\\d]{8,}$", value);
            default ->
                    !value.matches(".*\\p{Cntrl}.*");
        };
    }
}
