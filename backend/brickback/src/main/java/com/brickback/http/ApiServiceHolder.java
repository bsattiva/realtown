package com.brickback.http;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class ApiServiceHolder {
    public static ExternalApiService apiService;

    @Autowired
    public ApiServiceHolder(ExternalApiService externalApiService) {
        ApiServiceHolder.apiService = externalApiService;

    }
}
