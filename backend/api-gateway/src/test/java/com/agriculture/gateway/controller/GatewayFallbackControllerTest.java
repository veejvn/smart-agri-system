package com.agriculture.gateway.controller;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;

class GatewayFallbackControllerTest {

    private final WebTestClient webTestClient = WebTestClient
            .bindToController(new GatewayFallbackController())
            .build();

    @Test
    void returns503ProblemDetailOnGetFallback() {
        webTestClient.get()
                .uri("/fallback/user-service")
                .exchange()
                .expectStatus().isEqualTo(HttpStatus.SERVICE_UNAVAILABLE)
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody()
                .jsonPath("$.status").isEqualTo(503)
                .jsonPath("$.title").isEqualTo("Service Unavailable")
                .jsonPath("$.service").isEqualTo("user-service")
                .jsonPath("$.detail").isEqualTo("The user-service is currently unavailable. Please try again later.")
                .jsonPath("$.timestamp").isNotEmpty();
    }

    @Test
    void returns503ProblemDetailOnPostFallback() {
        webTestClient.post()
                .uri("/fallback/auth-service")
                .exchange()
                .expectStatus().isEqualTo(HttpStatus.SERVICE_UNAVAILABLE)
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody()
                .jsonPath("$.status").isEqualTo(503)
                .jsonPath("$.service").isEqualTo("auth-service");
    }
}
