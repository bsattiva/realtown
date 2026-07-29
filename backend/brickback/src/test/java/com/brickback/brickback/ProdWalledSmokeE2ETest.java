package com.brickback.brickback;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.PlaywrightException;
import com.microsoft.playwright.Response;
import io.github.cdimascio.dotenv.Dotenv;
import jakarta.mail.BodyPart;
import jakarta.mail.Folder;
import jakarta.mail.Message;
import jakarta.mail.Multipart;
import jakarta.mail.Session;
import jakarta.mail.Store;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@EnabledIfEnvironmentVariable(named = "RUN_PROD_E2E", matches = "true")
class ProdWalledSmokeE2ETest {

    private static final Dotenv DOTENV = Dotenv.configure().ignoreIfMissing().load();

    private static final String APP_URL = getEnv("PROD_E2E_BASE_URL", "https://testomedi.com");
    private static final String TEST_EMAIL = getRequiredEnv("PROD_E2E_EMAIL");
    private static final String TEST_ADMIN_TOKEN = getRequiredEnv("PROD_E2E_TEST_ADMIN_TOKEN");
    private static final String TEST_USERNAME = getEnv("PROD_E2E_USERNAME_PREFIX", "brickback-prod-e2e")
            + "-" + System.currentTimeMillis();
    private static final String TEST_PASSWORD = getEnv("PROD_E2E_PASSWORD", "Password123");
    private static final String RESET_PASSWORD = TEST_PASSWORD + "Reset";
    private static final boolean HEADLESS = Boolean.parseBoolean(getEnv("PROD_E2E_HEADLESS", "false"));
    private static final boolean VERIFY_RESET_EMAIL = Boolean.parseBoolean(getEnv("PROD_E2E_VERIFY_RESET_EMAIL", "false"));
    private static final String MAIL_HOST = getEnv("PROD_E2E_MAIL_HOST", "mail.livemail.co.uk");
    private static final String MAIL_PORT = getEnv("PROD_E2E_MAIL_PORT", "993");
    private static final String MAIL_USER = getEnv("PROD_E2E_MAIL_USER", TEST_EMAIL);
    private static final String MAIL_PASSWORD = getEnv("PROD_E2E_MAIL_PASSWORD", getEnv("MAIL_PASSWORD", ""));

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(20))
            .build();

    @Test
    void registersVerifiedUserAndChecksWalledAccessOnProd() throws Exception {
        waitForApplicationReady();
        cleanupTestUser();

        try (Playwright playwright = Playwright.create();
             Browser browser = playwright.chromium().launch(new BrowserType.LaunchOptions().setHeadless(HEADLESS));
             BrowserContext context = browser.newContext()) {

            Page page = context.newPage();
            register(page);
            markEmailVerified();
            configureWalledAccess();

            page.navigate(APP_URL + "/walled/test_path");
            completeKeycloakLoginIfPrompted(page);
            assertAuthorizedTestPath(page);

            String closedPathUrl = APP_URL + "/walled/closed_path";
            Response forbiddenResponse = page.waitForResponse(response -> response.url().startsWith(closedPathUrl), () -> {
                try {
                    page.navigate(closedPathUrl);
                } catch (PlaywrightException ignored) {
                    // Chromium reports 403 document navigations as net::ERR_HTTP_RESPONSE_CODE_FAILURE.
                }
            });
            assertNotNull(forbiddenResponse, "Expected /walled/closed_path navigation to return a response");
            assertEquals(403, forbiddenResponse.status(), "Expected closed_path to be blocked");

            verifyPasswordReset(browser);
        } finally {
            cleanupTestUser();
        }
    }

    private static void waitForApplicationReady() throws Exception {
        URI registerForm = URI.create(APP_URL + "/register-form");
        long deadline = System.currentTimeMillis() + Duration.ofMinutes(2).toMillis();
        Exception lastException = null;
        int lastStatus = 0;

        while (System.currentTimeMillis() < deadline) {
            try {
                HttpResponse<String> response = HTTP.send(HttpRequest.newBuilder(registerForm).GET().build(),
                        HttpResponse.BodyHandlers.ofString());
                lastStatus = response.statusCode();
                if (lastStatus >= 200 && lastStatus < 400) {
                    return;
                }
            } catch (Exception exception) {
                lastException = exception;
            }

            Thread.sleep(5000);
        }

        throw new IllegalStateException("Timed out waiting for " + registerForm
                + " to become ready. Last status: " + lastStatus, lastException);
    }

    private static void register(Page page) {
        registerThroughApi();

        page.navigate(APP_URL + "/registration-success");
        assertTrue(page.locator("text=Check your email").isVisible());
    }

    private static void registerThroughApi() {
        try {
            send(HttpRequest.newBuilder()
                    .uri(URI.create(APP_URL + "/register"))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString("""
                            {
                              "userName": "%s",
                              "email": "%s",
                              "password": "%s",
                              "firstName": "Prod",
                              "lastName": "Smoke"
                            }
                            """.formatted(jsonString(TEST_USERNAME), jsonString(TEST_EMAIL), jsonString(TEST_PASSWORD))))
                    .build());
        } catch (Exception exception) {
            throw new IllegalStateException("Failed to register production smoke user " + TEST_EMAIL, exception);
        }
    }

    private static void completeKeycloakLoginIfPrompted(Page page) {
        completeKeycloakLoginIfPrompted(page, TEST_PASSWORD);
    }

    private static void completeKeycloakLoginIfPrompted(Page page, String password) {
        long deadline = System.currentTimeMillis() + Duration.ofSeconds(90).toMillis();

        while (System.currentTimeMillis() < deadline) {
            if (page.locator("#username").isVisible()) {
                page.locator("#username").fill(TEST_USERNAME);
                page.locator("#password").fill(password);
                page.locator("#kc-login").click();
                page.waitForLoadState();
                return;
            }

            String currentUrl = page.url();
            String body = page.locator("body").innerText();
            if (currentUrl.contains("/realms/") || body.contains("502 Bad Gateway")) {
                page.waitForTimeout(3000);
                page.reload();
                continue;
            }

            return;
        }

        String body = page.locator("body").innerText();
        throw new AssertionError("Timed out waiting for Keycloak login page. Current URL: "
                + page.url() + ". Body: " + body);
    }

    private static void cleanupTestUser() throws Exception {
        send(HttpRequest.newBuilder()
                .uri(URI.create(APP_URL + "/test-admin/users"))
                .header("Content-Type", "application/json")
                .header("X-Test-Cleanup-Token", TEST_ADMIN_TOKEN)
                .method("DELETE", HttpRequest.BodyPublishers.ofString("""
                        {"email":"%s"}
                        """.formatted(TEST_EMAIL)))
                .build());
    }

    private static void markEmailVerified() throws Exception {
        send(HttpRequest.newBuilder()
                .uri(URI.create(APP_URL + "/test-admin/users/verify-email"))
                .header("Content-Type", "application/json")
                .header("X-Test-Cleanup-Token", TEST_ADMIN_TOKEN)
                .POST(HttpRequest.BodyPublishers.ofString("""
                        {"email":"%s"}
                        """.formatted(TEST_EMAIL)))
                .build());
    }

    private static void configureWalledAccess() throws Exception {
        send(HttpRequest.newBuilder()
                .uri(URI.create(APP_URL + "/test-admin/walled-access"))
                .header("Content-Type", "application/json")
                .header("X-Test-Cleanup-Token", TEST_ADMIN_TOKEN)
                .POST(HttpRequest.BodyPublishers.ofString("""
                        {
                          "email": "%s",
                          "userLevel": 3,
                          "resources": [
                            {"resource": "test_path", "level": 2},
                            {"resource": "closed_path", "level": 4}
                          ]
                        }
                        """.formatted(TEST_EMAIL)))
                .build());
    }

    private static void verifyPasswordReset(Browser browser) throws Exception {
        try (BrowserContext resetContext = browser.newContext()) {
            Page page = resetContext.newPage();
            page.navigate(APP_URL + "/forgot-password");
            page.locator("#email").fill(TEST_EMAIL);
            page.locator("#forgot-password-form button[type=submit]").click();
            page.locator("text=If that email exists, a reset link has been sent.")
                    .waitFor(new com.microsoft.playwright.Locator.WaitForOptions().setTimeout(5000));

            String token = getLatestPasswordResetToken();
            assertNotNull(token, "Expected the password reset endpoint to expose a token for the test user");

            if (VERIFY_RESET_EMAIL) {
                waitForResetEmailContainingToken(token);
            }

            page.navigate(APP_URL + "/reset-password?token=" + token);
            page.locator("#password").fill(RESET_PASSWORD);
            page.locator("#confirmPassword").fill(RESET_PASSWORD);
            page.locator("#reset-password-form button[type=submit]").click();

            page.locator("#reset-success-panel")
                    .waitFor(new com.microsoft.playwright.Locator.WaitForOptions().setTimeout(5000));
            page.locator("#login-link").click();
            completeKeycloakLoginIfPrompted(page, RESET_PASSWORD);

            page.navigate(APP_URL + "/walled/test_path");
            completeKeycloakLoginIfPrompted(page, RESET_PASSWORD);
            assertAuthorizedTestPath(page);
        }
    }

    private static void assertAuthorizedTestPath(Page page) {
        String expectedBody = "this test resource is authorized";
        long deadline = System.currentTimeMillis() + Duration.ofSeconds(30).toMillis();

        while (System.currentTimeMillis() < deadline) {
            String body = page.locator("body").innerText();
            if (body.contains(expectedBody)) {
                return;
            }
            page.waitForTimeout(500);
        }

        String body = page.locator("body").innerText();
        assertTrue(body.contains(expectedBody),
                "Expected /walled/test_path to show the authorized test resource body. Current URL: "
                        + page.url() + ". Body: " + body);
    }

    private static String getLatestPasswordResetToken() throws Exception {
        return send(HttpRequest.newBuilder()
                .uri(URI.create(APP_URL + "/test-admin/password-reset-token"))
                .header("Content-Type", "application/json")
                .header("X-Test-Cleanup-Token", TEST_ADMIN_TOKEN)
                .POST(HttpRequest.BodyPublishers.ofString("""
                        {"email":"%s"}
                        """.formatted(TEST_EMAIL)))
                .build()).trim();
    }

    private static void waitForResetEmailContainingToken(String token) throws Exception {
        if (MAIL_PASSWORD.isBlank()) {
            throw new IllegalStateException("PROD_E2E_MAIL_PASSWORD or MAIL_PASSWORD is required when PROD_E2E_VERIFY_RESET_EMAIL=true");
        }

        long deadline = System.currentTimeMillis() + Duration.ofSeconds(90).toMillis();
        while (System.currentTimeMillis() < deadline) {
            if (mailboxContains(token)) {
                return;
            }
            Thread.sleep(5000);
        }

        throw new AssertionError("Expected reset email containing token " + token + " in mailbox " + MAIL_USER);
    }

    private static boolean mailboxContains(String token) throws Exception {
        Properties properties = new Properties();
        properties.put("mail.store.protocol", "imaps");
        properties.put("mail.imaps.host", MAIL_HOST);
        properties.put("mail.imaps.port", MAIL_PORT);
        properties.put("mail.imaps.ssl.enable", "true");

        Session session = Session.getInstance(properties);
        try (Store store = session.getStore("imaps")) {
            store.connect(MAIL_HOST, Integer.parseInt(MAIL_PORT), MAIL_USER, MAIL_PASSWORD);
            try (Folder inbox = store.getFolder("INBOX")) {
                inbox.open(Folder.READ_ONLY);
                int messageCount = inbox.getMessageCount();
                int firstMessage = Math.max(1, messageCount - 20);
                Message[] messages = inbox.getMessages(firstMessage, messageCount);

                for (int i = messages.length - 1; i >= 0; i--) {
                    if (messageText(messages[i]).contains(token)) {
                        return true;
                    }
                }
                return false;
            }
        }
    }

    private static String messageText(Message message) throws Exception {
        Object content = message.getContent();
        if (content instanceof String text) {
            return text;
        }
        if (content instanceof Multipart multipart) {
            StringBuilder text = new StringBuilder();
            for (int i = 0; i < multipart.getCount(); i++) {
                BodyPart part = multipart.getBodyPart(i);
                Object partContent = part.getContent();
                if (partContent instanceof String partText) {
                    text.append(partText).append('\n');
                } else if (partContent instanceof Multipart nested) {
                    text.append(multipartText(nested)).append('\n');
                } else if (partContent instanceof InputStream inputStream) {
                    text.append(new String(inputStream.readAllBytes())).append('\n');
                }
            }
            return text.toString();
        }
        return String.valueOf(content);
    }

    private static String multipartText(Multipart multipart) throws Exception {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < multipart.getCount(); i++) {
            Object content = multipart.getBodyPart(i).getContent();
            if (content instanceof String partText) {
                text.append(partText).append('\n');
            }
        }
        return text.toString();
    }

    private static String send(HttpRequest request) throws Exception {
        HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() >= 400) {
            throw new IllegalStateException("HTTP " + response.statusCode() + " from " + request.uri()
                    + ": " + response.body());
        }
        return response.body();
    }

    private static String jsonString(String value) {
        return value
                .replace("\\", "\\\\")
                .replace("\"", "\\\"");
    }

    private static String getRequiredEnv(String key) {
        String value = getEnv(key, "");
        if (value.isBlank()) {
            throw new IllegalStateException(key + " is required for prod e2e tests");
        }
        return value;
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
}
