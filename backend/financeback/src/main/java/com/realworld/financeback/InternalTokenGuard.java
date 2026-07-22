package com.realworld.financeback;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class InternalTokenGuard {
    public static final String HEADER = "X-Internal-Finance-Token";

    private final String expectedToken;

    public InternalTokenGuard(@Value("${finance.internal-token}") String expectedToken) {
        this.expectedToken = expectedToken;
    }

    public void requireValid(String token) {
        if (token == null || token.isBlank() || !token.equals(expectedToken)) {
            throw new UnauthorizedInternalRequestException();
        }
    }
}
