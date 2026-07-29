package com.brickback.controllers.controller;

import com.brickback.controllers.UserService;
import com.brickback.utils.HttpHelper;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class TestCleanupController {

    private final UserService userService;
    private final JdbcTemplate jdbcTemplate;
    private final boolean cleanupEnabled;
    private final String cleanupToken;

    public TestCleanupController(UserService userService,
                                 JdbcTemplate jdbcTemplate,
                                 @Value("${test.cleanup.enabled:false}") boolean cleanupEnabled,
                                 @Value("${test.cleanup.token:}") String cleanupToken) {
        this.userService = userService;
        this.jdbcTemplate = jdbcTemplate;
        this.cleanupEnabled = cleanupEnabled;
        this.cleanupToken = cleanupToken;
    }

    @DeleteMapping("/test-admin/users")
    public ResponseEntity<String> deleteTestUser(@RequestHeader(value = "X-Test-Cleanup-Token", required = false) String token,
                                                 @Valid @RequestBody DeleteUserRequest request) {
        if (!cleanupEnabled) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Not found");
        }
        if (cleanupToken.isBlank() || !cleanupToken.equals(token)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Forbidden");
        }

        userService.deleteUserByEmail(request.email());
        return ResponseEntity.ok("Deleted user " + request.email());
    }

    @PostMapping("/test-admin/users/verify-email")
    public ResponseEntity<String> verifyEmail(@RequestHeader(value = "X-Test-Cleanup-Token", required = false) String token,
                                              @Valid @RequestBody DeleteUserRequest request) {
        ResponseEntity<String> authFailure = validateTestAdminRequest(token);
        if (authFailure != null) {
            return authFailure;
        }

        int status = HttpHelper.markKeycloakEmailVerified(request.email());
        if (status < 200 || status >= 300) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .body("Keycloak email verification update failed with status " + status);
        }

        return ResponseEntity.ok("Verified email " + request.email());
    }

    @PostMapping("/test-admin/walled-access")
    public ResponseEntity<String> configureWalledAccess(@RequestHeader(value = "X-Test-Cleanup-Token", required = false) String token,
                                                        @Valid @RequestBody WalledAccessRequest request) {
        ResponseEntity<String> authFailure = validateTestAdminRequest(token);
        if (authFailure != null) {
            return authFailure;
        }

        int userId = userService.findUserIdByEmail(request.email());
        jdbcTemplate.update("""
                        insert into profile (id, level) values (?, ?)
                        on conflict (id) do update set level = excluded.level
                        """,
                userId,
                request.userLevel());

        for (ResourceLevel resource : request.resources()) {
            jdbcTemplate.update("""
                            insert into resource_profile (resource, level) values (?, ?)
                            on conflict (resource) do update set level = excluded.level
                            """,
                    resource.resource(),
                    resource.level());
        }

        return ResponseEntity.ok("Configured walled access for " + request.email());
    }

    @PostMapping("/test-admin/password-reset-token")
    public ResponseEntity<String> getPasswordResetToken(@RequestHeader(value = "X-Test-Cleanup-Token", required = false) String token,
                                                        @Valid @RequestBody DeleteUserRequest request) {
        ResponseEntity<String> authFailure = validateTestAdminRequest(token);
        if (authFailure != null) {
            return authFailure;
        }

        return ResponseEntity.ok(userService.getResetTokenByEmail(request.email()));
    }

    private ResponseEntity<String> validateTestAdminRequest(String token) {
        if (!cleanupEnabled) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Not found");
        }
        if (cleanupToken.isBlank() || !cleanupToken.equals(token)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Forbidden");
        }
        return null;
    }

    public record DeleteUserRequest(@NotBlank @Email String email) {
    }

    public record WalledAccessRequest(@NotBlank @Email String email,
                                      @Min(0) int userLevel,
                                      @NotNull @Valid List<ResourceLevel> resources) {
    }

    public record ResourceLevel(@NotBlank String resource, @Min(0) int level) {
    }
}
