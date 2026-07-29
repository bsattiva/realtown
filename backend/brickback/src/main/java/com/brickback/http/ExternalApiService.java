package com.brickback.http;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.Map;

@Service
public class ExternalApiService {


    private final WebClient webClient;

    public ExternalApiService(@Value("${external.api.base-url}") String baseUrl,
                              WebClient.Builder webClientBuilder) {
        this.webClient = webClientBuilder.baseUrl(baseUrl).build();
    }

    public Mono<String> getData() {
        return webClient.get()
                .uri("/data")
                .retrieve()
                .bodyToMono(String.class);
    }


    public Mono<Map<String, Object>> sendPostRequest(Object formData, String path) {
        return webClient.post()
                .uri(path)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .bodyValue(formData)
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<Map<String, Object>>() {});
    }

    public Mono<Integer> sendDelete(String path, String token) {
        return webClient.delete()
                .uri(path)
                .headers(headers -> headers.setBearerAuth(token))
                .exchangeToMono(response -> Mono.just(response.statusCode().value()));
    }




    public Mono<String> sendGet(String path, String token) {
        return webClient.get()
                .uri(path)
                .headers(headers -> headers.setBearerAuth(token))
                .retrieve()
                .bodyToMono(String.class);
    }

    public Mono<Integer> sendPut(Object payload, String path, String token) {
        return webClient.put()
                .uri(path)
                .contentType(MediaType.APPLICATION_JSON)
                .headers(headers -> headers.setBearerAuth(token))
                .bodyValue(payload)
                .exchangeToMono(response -> Mono.just(response.statusCode().value()));
    }

    public Mono<Integer> sendPutWithoutBody(String path, String token) {
        return webClient.put()
                .uri(path)
                .headers(headers -> headers.setBearerAuth(token))
                .exchangeToMono(response -> Mono.just(response.statusCode().value()));
    }

    public Mono<Integer> sendPostAndGetStatus(Object payload, String path, String token) {
        return webClient.post()
                .uri(path)
                .contentType(MediaType.APPLICATION_JSON)
                .headers(headers -> headers.setBearerAuth(token))
                .bodyValue(payload)
                .exchangeToMono(response -> {
                    HttpStatusCode statusCode = response.statusCode();

                    if (statusCode.isError()) {
                        // Read the error body to log or propagate it
                        return response.bodyToMono(String.class)
                                .defaultIfEmpty("") // In case body is empty
                                .flatMap(body -> {
                                    // Log or handle the error message here if you want
                                    System.err.println("Error response body: " + body);
                                    return Mono.just(statusCode.value());
                                });
                    } else {
                        return Mono.just(statusCode.value());
                    }
                });
    }

}

