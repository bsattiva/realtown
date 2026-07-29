package com.brickback.brickback;

import com.brickback.controllers.UserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.UseMainMethod;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        useMainMethod = UseMainMethod.ALWAYS
)
class RegistrationFlowTest {
    static {
        io.github.cdimascio.dotenv.Dotenv dotenv = io.github.cdimascio.dotenv.Dotenv.load();
        dotenv.entries().forEach(entry ->
                System.setProperty(entry.getKey(), entry.getValue())
        );
    }

    private static final String TEST_EMAIL = "papazaitsa@gmail.com";
    private static final String TEST_USER_NAME = "Max";
    private static final String TEST_FIRST_NAME = "Brickback";
    private static final String TEST_LAST_NAME = "Test";
    private static final String TEST_PASSWORD = "Password123";
    private static final String NEW_PASSWORD = "Password456";

    @Autowired
    private UserService userService;

    @Autowired
    private TestRestTemplate restTemplate;

    @LocalServerPort
    private int port;

    @BeforeEach
    void setUp() {
        userService.deleteUserByEmail(TEST_EMAIL);
    }

    @AfterEach
    void tearDown() {
       // userService.deleteUserByEmail(TEST_EMAIL);
    }

    @Test
    void passwordResetEmail() {
        registerUser();
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("address", "localhost");

        Map<String, String> body = Map.of("email", TEST_EMAIL);

        ResponseEntity<String> response = restTemplate.postForEntity(
                "http://localhost:" + port + "/auth/forgot-password",
                new HttpEntity<>(body, headers),
                String.class
        );
        System.out.println("STATUS: " + response.getStatusCode());
        System.out.println("BODY: " + response.getBody());
        System.out.println("HEADERS: " + response.getHeaders());
        assertTrue(response.getStatusCode().is2xxSuccessful());
        assertEquals("Password reset email sent", response.getBody());
    }

    void sendResetPasswordEmail() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("address", "localhost");

        Map<String, String> body = Map.of("email", TEST_EMAIL);

        ResponseEntity<String> response = restTemplate.postForEntity(
                "http://localhost:" + port + "/auth/forgot-password",
                new HttpEntity<>(body, headers),
                String.class
        );
    }

    void registerUser() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        Map<String, String> body = Map.of(
                "userName", TEST_USER_NAME,
                "password", TEST_PASSWORD,
                "email", TEST_EMAIL,
                "firstName", TEST_FIRST_NAME,
                "lastName", TEST_LAST_NAME
        );

        ResponseEntity<String> response = restTemplate.postForEntity(
                "http://localhost:" + port + "/register",
                new HttpEntity<>(body, headers),
                String.class
        );


    }

    @Test
    void testResetPassword() {
        registerUser();
        sendResetPasswordEmail();
        final var token = userService.getResetTokenByEmail(TEST_EMAIL);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("address", "localhost");

        Map<String, String> body = new HashMap<>();
        body.put("token", token);
        body.put("email", TEST_EMAIL);
        body.put("password", NEW_PASSWORD);

        ResponseEntity<String> response = restTemplate.postForEntity(
                "http://localhost:" + port + "/auth/reset",
                new HttpEntity<>(body, headers),
                String.class
        );
        System.out.println("STATUS: " + response.getStatusCode());
        System.out.println("BODY: " + response.getBody());
        System.out.println("HEADERS: " + response.getHeaders());
        assertTrue(response.getStatusCode().is2xxSuccessful());
        assertEquals("Password has been reset", response.getBody());
    }
    @Test
    void shouldDeleteExistingUserAndRegisterNewOne() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        Map<String, String> body = Map.of(
                "userName", TEST_USER_NAME,
                "password", TEST_PASSWORD,
                "email", TEST_EMAIL,
                "firstName", TEST_FIRST_NAME,
                "lastName", TEST_LAST_NAME
        );

        ResponseEntity<String> response = restTemplate.postForEntity(
                "http://localhost:" + port + "/register",
                new HttpEntity<>(body, headers),
                String.class
        );

        assertTrue(response.getStatusCode().is2xxSuccessful());
        assertEquals("201", response.getBody());
    }
}