package com.brickback.brickback;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.PlaywrightException;
import com.microsoft.playwright.Response;
import io.github.cdimascio.dotenv.Dotenv;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.DriverManager;
import java.time.Duration;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@EnabledIfEnvironmentVariable(named = "RUN_E2E", matches = "true")
class RegistrationEmailVerificationE2ETest {

    private static final Dotenv DOTENV = Dotenv.configure().ignoreIfMissing().load();

    private static final String APP_URL = getEnv("BASE_URL", "http://localhost:8081");
    private static final String KEYCLOAK_URL = getEnv("KEYCLOAK_URL", "http://localhost:8083");
    private static final String MAILPIT_URL = getEnv("MAILPIT_URL", "http://localhost:8025");
    private static final String JDBC_URL = getEnv("JDBC_URL",
            "jdbc:postgresql://localhost:5432/" + getEnv("DATABASE", "user"));
    private static final String JDBC_USER = getEnv("POSTGRES_USER", "postgres");
    private static final String JDBC_PASSWORD = getEnv("POSTGRES_PASSWORD", "postgres");
    private static final String TEST_EMAIL = getEnv("E2E_TEST_EMAIL", "brickback.e2e@example.test");
    private static final String TEST_USERNAME = getEnv("E2E_TEST_USERNAME", "brickback-e2e");
    private static final String TEST_PASSWORD = getEnv("E2E_TEST_PASSWORD", "Password123");
    private static final String TEST_FIRST_NAME = "Brickback";
    private static final String TEST_LAST_NAME = "E2E";

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    @BeforeEach
    void setUp() throws Exception {
        configureKeycloakSmtpForMailpit();
        clearMailpitInbox();
        deleteKeycloakUserByEmail(TEST_EMAIL);
        deleteLocalUserByEmail(TEST_EMAIL);
    }

    @Test
    void registersVerifiesEmailAndLogsIn() throws Exception {
        try (Playwright playwright = Playwright.create();
             Browser browser = playwright.chromium().launch(new BrowserType.LaunchOptions().setHeadless(false));
             BrowserContext context = browser.newContext()) {

            Page page = context.newPage();
            page.navigate(APP_URL + "/register-form");

            page.locator("#firstName").fill(TEST_FIRST_NAME);
            page.locator("#lastName").fill(TEST_LAST_NAME);
            page.locator("#userName").fill(TEST_USERNAME);
            page.locator("#email").fill(TEST_EMAIL);
            page.locator("#password").fill(TEST_PASSWORD);
            page.locator("#confirmPassword").fill(TEST_PASSWORD);
            page.locator("#register-submit").click();

            page.waitForURL("**/registration-success");
            assertTrue(page.locator("text=Check your email").isVisible());

            String activationLink = waitForActivationLink(TEST_EMAIL);
            assertNotNull(activationLink, "Expected Keycloak verification email to contain an activation link");

            page.navigate(activationLink);
            completeKeycloakLoginIfPrompted(page, TEST_PASSWORD);
            completeKeycloakActionIfPrompted(page);
            waitUntilEmailVerified(TEST_EMAIL, page);

            page.navigate(APP_URL + "/registration-success");
            page.locator("#login-link").click();

            completeKeycloakLoginIfPrompted(page, TEST_PASSWORD);

            page.waitForURL("**/walled**");
            String body = page.locator("body").innerText();
            assertTrue(body.contains(TEST_EMAIL), "Expected /walled to show the logged-in user's email");
            assertTrue(body.contains("\"verified\":true"), "Expected /walled to show a verified email claim");

            verifyPasswordResetFlow(browser);
        }
    }

    @Test
    void walledResourceUsesAuthHelperForAllowedAndForbiddenResources() throws Exception {
        try (Playwright playwright = Playwright.create();
             Browser browser = playwright.chromium().launch(new BrowserType.LaunchOptions().setHeadless(false));
             BrowserContext context = browser.newContext()) {

            Page page = context.newPage();
            registerVerifyEmailAndLogin(page, TEST_PASSWORD);
            configureWalledResourceProfiles(TEST_EMAIL);

            page.navigate(APP_URL + "/walled/test_path");
            completeKeycloakLoginIfPrompted(page, TEST_PASSWORD);
            page.waitForURL("**/walled/test_path");
            assertTrue(page.locator("body").innerText().contains("this test resource is authorized"),
                    "Expected the authorized test resource body to be shown through /walled/test_path");

            String closedPathUrl = APP_URL + "/walled/closed_path";
            Response forbiddenResponse = page.waitForResponse(response -> response.url().equals(closedPathUrl), () -> {
                try {
                    page.navigate(closedPathUrl);
                } catch (PlaywrightException ignored) {
                    // Chromium reports 403 document navigations as net::ERR_HTTP_RESPONSE_CODE_FAILURE.
                }
            });
            assertNotNull(forbiddenResponse, "Expected /walled/closed_path navigation to return a response");
            assertEquals(403, forbiddenResponse.status(), "Expected closed_path to be blocked by AuthHelper");
        }
    }

    private static void registerVerifyEmailAndLogin(Page page, String password) throws Exception {
        page.navigate(APP_URL + "/register-form");

        page.locator("#firstName").fill(TEST_FIRST_NAME);
        page.locator("#lastName").fill(TEST_LAST_NAME);
        page.locator("#userName").fill(TEST_USERNAME);
        page.locator("#email").fill(TEST_EMAIL);
        page.locator("#password").fill(password);
        page.locator("#confirmPassword").fill(password);
        page.locator("#register-submit").click();

        page.waitForURL("**/registration-success");
        String activationLink = waitForActivationLink(TEST_EMAIL);
        assertNotNull(activationLink, "Expected Keycloak verification email to contain an activation link");

        page.navigate(activationLink);
        completeKeycloakLoginIfPrompted(page, password);
        completeKeycloakActionIfPrompted(page);
        waitUntilEmailVerified(TEST_EMAIL, page);

        page.navigate(APP_URL + "/registration-success");
        page.locator("#login-link").click();
        completeKeycloakLoginIfPrompted(page, password);
        page.waitForURL("**/walled");
    }

    private static void verifyPasswordResetFlow(Browser browser) throws Exception {
        String newPassword = TEST_PASSWORD + "Reset";
        clearMailpitInbox();

        try (BrowserContext resetContext = browser.newContext()) {
            Page page = resetContext.newPage();
            page.navigate(APP_URL + "/walled");

            page.locator("a:has-text('Forgot password?')").click();
            page.waitForURL("**/forgot-password");

            page.locator("#email").fill(TEST_EMAIL);
            page.locator("#forgot-password-form button[type=submit]").click();
            page.locator("text=If that email exists, a reset link has been sent.")
                    .waitFor(new com.microsoft.playwright.Locator.WaitForOptions().setTimeout(5000));

            String resetLink = waitForPasswordResetLink(TEST_EMAIL);
            assertNotNull(resetLink, "Expected password reset email to contain a reset link");

            page.navigate(resetLink);
            page.locator("#password").fill(newPassword);
            page.locator("#confirmPassword").fill(newPassword);
            page.locator("#reset-password-form button[type=submit]").click();

            page.locator("#reset-success-panel")
                    .waitFor(new com.microsoft.playwright.Locator.WaitForOptions().setTimeout(5000));
            page.locator("text=Your password has been reset.")
                    .waitFor(new com.microsoft.playwright.Locator.WaitForOptions().setTimeout(5000));

            page.locator("#login-link").click();
            completeKeycloakLoginIfPrompted(page, newPassword);

            page.waitForURL("**/walled**");
            String body = page.locator("body").innerText();
            assertTrue(body.contains(TEST_EMAIL), "Expected login with reset password to reach /walled");
            assertTrue(body.contains("\"verified\":true"), "Expected reset-password login to keep verified email claim");
        }
    }

    private static void completeKeycloakLoginIfPrompted(Page page, String password) {
        try {
            page.locator("#username").waitFor(new com.microsoft.playwright.Locator.WaitForOptions()
                    .setTimeout(3000));
        } catch (com.microsoft.playwright.TimeoutError ignored) {
            return;
        }

        page.locator("#username").fill(TEST_USERNAME);
        page.locator("#password").fill(password);
        page.locator("#kc-login").click();
        page.waitForLoadState();
    }

    private static void completeKeycloakActionIfPrompted(Page page) {
        String[] selectors = {
                "#kc-accept",
                "#kc-form-buttons input[type=submit]",
                "input[type=submit]",
                "a:has-text('Click here')",
                "a:has-text('Continue')"
        };

        for (String selector : selectors) {
            try {
                var locator = page.locator(selector).first();
                if (locator.isVisible()) {
                    locator.click();
                    page.waitForLoadState();
                    return;
                }
            } catch (RuntimeException ignored) {
                // Try the next Keycloak theme/action variant.
            }
        }
    }

    private static void configureKeycloakSmtpForMailpit() throws Exception {
        String token = getAdminAccessToken();
        JSONObject realm = new JSONObject(send(HttpRequest.newBuilder()
                .uri(URI.create(KEYCLOAK_URL + "/admin/realms/dev"))
                .header("Authorization", "Bearer " + token)
                .GET()
                .build()));

        JSONObject smtpServer = new JSONObject()
                .put("host", "mailpit")
                .put("port", "1025")
                .put("from", "no-reply@brickback.test")
                .put("fromDisplayName", "Brickback")
                .put("auth", "false")
                .put("ssl", "false")
                .put("starttls", "false");

        realm.put("smtpServer", smtpServer);

        send(HttpRequest.newBuilder()
                .uri(URI.create(KEYCLOAK_URL + "/admin/realms/dev"))
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(realm.toString()))
                .build());
    }

    private static void deleteKeycloakUserByEmail(String email) throws Exception {
        String token = getAdminAccessToken();
        JSONArray users = new JSONArray(send(HttpRequest.newBuilder()
                .uri(URI.create(KEYCLOAK_URL + "/admin/realms/dev/users?email="
                        + URLEncoder.encode(email, StandardCharsets.UTF_8)))
                .header("Authorization", "Bearer " + token)
                .GET()
                .build()));

        for (int i = 0; i < users.length(); i++) {
            String userId = users.getJSONObject(i).getString("id");
            send(HttpRequest.newBuilder()
                    .uri(URI.create(KEYCLOAK_URL + "/admin/realms/dev/users/" + userId))
                    .header("Authorization", "Bearer " + token)
                    .DELETE()
                    .build());
        }
    }

    private static void waitUntilEmailVerified(String email, Page page) throws Exception {
        long deadline = System.currentTimeMillis() + Duration.ofSeconds(20).toMillis();
        while (System.currentTimeMillis() < deadline) {
            if (isKeycloakEmailVerified(email)) {
                return;
            }
            Thread.sleep(500);
        }
        throw new AssertionError("Expected Keycloak to mark email as verified. Current URL: "
                + page.url() + ". Body: " + page.locator("body").innerText());
    }

    private static boolean isKeycloakEmailVerified(String email) throws Exception {
        String token = getAdminAccessToken();
        JSONArray users = new JSONArray(send(HttpRequest.newBuilder()
                .uri(URI.create(KEYCLOAK_URL + "/admin/realms/dev/users?email="
                        + URLEncoder.encode(email, StandardCharsets.UTF_8)))
                .header("Authorization", "Bearer " + token)
                .GET()
                .build()));

        return users.length() > 0 && users.getJSONObject(0).optBoolean("emailVerified", false);
    }

    private static void deleteLocalUserByEmail(String email) throws Exception {
        try (var connection = DriverManager.getConnection(JDBC_URL, JDBC_USER, JDBC_PASSWORD);
             var statement = connection.prepareStatement("delete from users where hash_email = ?")) {
            statement.setString(1, sha256(email.toLowerCase().trim()));
            statement.executeUpdate();
        }
    }

    private static void configureWalledResourceProfiles(String email) throws Exception {
        try (var connection = DriverManager.getConnection(JDBC_URL, JDBC_USER, JDBC_PASSWORD)) {
            try (var statement = connection.createStatement()) {
                statement.executeUpdate("create table if not exists profile (id integer primary key, level integer not null)");
                statement.executeUpdate("create table if not exists resource_profile (resource varchar(255) primary key, level integer not null)");
            }

            int userId;
            try (var statement = connection.prepareStatement("select id from users where hash_email = ?")) {
                statement.setString(1, sha256(email.toLowerCase().trim()));
                try (var resultSet = statement.executeQuery()) {
                    if (!resultSet.next()) {
                        throw new IllegalStateException("Local test user was not created for " + email);
                    }
                    userId = resultSet.getInt("id");
                }
            }

            try (var statement = connection.prepareStatement(
                    "insert into profile (id, level) values (?, 3) on conflict (id) do update set level = excluded.level")) {
                statement.setInt(1, userId);
                statement.executeUpdate();
            }

            upsertResourceLevel(connection, "test_path", 2);
            upsertResourceLevel(connection, "closed_path", 4);
        }
    }

    private static void upsertResourceLevel(java.sql.Connection connection, String resource, int level) throws Exception {
        try (var statement = connection.prepareStatement(
                "insert into resource_profile (resource, level) values (?, ?) "
                        + "on conflict (resource) do update set level = excluded.level")) {
            statement.setString(1, resource);
            statement.setInt(2, level);
            statement.executeUpdate();
        }
    }

    private static String getAdminAccessToken() throws Exception {
        String body = formValue("client_id", "admin-cli")
                + "&" + formValue("grant_type", "password")
                + "&" + formValue("username", getEnv("KEYCLOAK_ADMIN", "admin"))
                + "&" + formValue("password", getEnv("KEYCLOAK_PASSWORD", "admin"));

        JSONObject response = new JSONObject(send(HttpRequest.newBuilder()
                .uri(URI.create(KEYCLOAK_URL + "/realms/master/protocol/openid-connect/token"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build()));

        return response.getString("access_token");
    }

    private static String waitForActivationLink(String recipient) throws Exception {
        return waitForMailLink(recipient, "/realms/dev/login-actions/action-token");
    }

    private static String waitForPasswordResetLink(String recipient) throws Exception {
        return waitForMailLink(recipient, "/reset-password?token=");
    }

    private static String waitForMailLink(String recipient, String expectedFragment) throws Exception {
        long deadline = System.currentTimeMillis() + Duration.ofSeconds(45).toMillis();
        while (System.currentTimeMillis() < deadline) {
            String link = findMailLink(recipient, expectedFragment);
            if (link != null) {
                return link;
            }
            Thread.sleep(1000);
        }
        return null;
    }

    private static String findMailLink(String recipient, String expectedFragment) throws Exception {
        JSONObject inbox = new JSONObject(send(HttpRequest.newBuilder()
                .uri(URI.create(MAILPIT_URL + "/api/v1/messages"))
                .GET()
                .build()));

        JSONArray messages = inbox.optJSONArray("messages");
        if (messages == null) {
            return null;
        }

        for (int i = 0; i < messages.length(); i++) {
            JSONObject summary = messages.getJSONObject(i);
            if (!messageIsForRecipient(summary, recipient)) {
                continue;
            }

            String id = summary.optString("ID", summary.optString("id", ""));
            if (id.isBlank()) {
                continue;
            }

            JSONObject message = new JSONObject(send(HttpRequest.newBuilder()
                    .uri(URI.create(MAILPIT_URL + "/api/v1/message/" + id))
                    .GET()
                    .build()));

            String content = message.optString("Text", "") + "\n" + message.optString("HTML", "");
            String link = extractLinkContaining(content, expectedFragment);
            if (link != null) {
                return link;
            }
        }

        return null;
    }

    private static boolean messageIsForRecipient(JSONObject summary, String recipient) {
        String message = summary.toString().toLowerCase();
        return message.contains(recipient.toLowerCase());
    }

    private static String extractLinkContaining(String content, String expectedFragment) {
        var matcher = Pattern.compile("https?://[^\\s\"'<>]+").matcher(content);
        while (matcher.find()) {
            String link = matcher.group()
                    .replace("&amp;", "&")
                    .replace("&#61;", "=");
            if (link.contains(expectedFragment)) {
                return link;
            }
        }
        return null;
    }

    private static void clearMailpitInbox() throws IOException, InterruptedException {
        send(HttpRequest.newBuilder()
                .uri(URI.create(MAILPIT_URL + "/api/v1/messages"))
                .DELETE()
                .build());
    }

    private static String send(HttpRequest request) throws IOException, InterruptedException {
        HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() >= 400) {
            throw new IllegalStateException("HTTP " + response.statusCode() + " from " + request.uri()
                    + ": " + response.body());
        }
        return response.body();
    }

    private static String formValue(String key, String value) {
        return URLEncoder.encode(key, StandardCharsets.UTF_8)
                + "="
                + URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static String getEnv(String key, String defaultValue) {
        String value = System.getenv(key);
        if (value != null && !value.isBlank()) {
            return value;
        }
        value = DOTENV.get(key);
        if (value != null && !value.isBlank()) {
            return value;
        }
        return defaultValue;
    }

    private static String sha256(String value) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] encodedHash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
        StringBuilder hex = new StringBuilder(encodedHash.length * 2);
        for (byte b : encodedHash) {
            hex.append(String.format("%02x", b));
        }
        return hex.toString();
    }
}
