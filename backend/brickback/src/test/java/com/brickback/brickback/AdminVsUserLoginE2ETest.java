package com.brickback.brickback;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import io.github.cdimascio.dotenv.Dotenv;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@EnabledIfEnvironmentVariable(named = "RUN_AUTH_E2E", matches = "true")
class AdminVsUserLoginE2ETest {

    private static final Dotenv DOTENV = Dotenv.configure().ignoreIfMissing().load();

    private static final String APP_URL = getEnv("BASE_URL", "http://localhost:8082");
    private static final String KEYCLOAK_URL = getEnv("KEYCLOAK_URL", "http://localhost:8084");
    private static final String TEST_ADMIN_TOKEN = getEnv("TEST_CLEANUP_TOKEN", "ksdjas9q3e2iqkasdjak");
    private static final String TEST_PASSWORD = getEnv("AUTH_E2E_PASSWORD", "Password123");
    private static final boolean HEADLESS = Boolean.parseBoolean(getEnv("AUTH_E2E_HEADLESS", "true"));
    private static final String RUN_ID = Long.toString(System.currentTimeMillis());
    private static final TestUser NORMAL_USER = new TestUser(
            "auth-normal-" + RUN_ID,
            "brickback-auth-normal-" + RUN_ID + "@example.test",
            0
    );
    private static final TestUser ADMIN_USER = new TestUser(
            "auth-admin-" + RUN_ID,
            "brickback-auth-admin-" + RUN_ID + "@example.test",
            9999
    );

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .build();

    @Test
    void realLoginSeparatesNormalUserProfileFromAdminOnlyFinanceArea() throws Exception {
        waitForApplicationReady();
        configureKeycloakSmtpForMailpit();
        createVerifiedUserWithLevel(NORMAL_USER);
        createVerifiedUserWithLevel(ADMIN_USER);

        try (Playwright playwright = Playwright.create();
             Browser browser = playwright.chromium().launch(new BrowserType.LaunchOptions().setHeadless(HEADLESS))) {

            try (BrowserContext normalContext = browser.newContext()) {
                Page normalPage = normalContext.newPage();

                normalPage.navigate(APP_URL + "/profile");
                completeKeycloakLogin(normalPage, NORMAL_USER);
                waitForUrlContaining(normalPage, "/profile");

                String profileBody = normalPage.locator("body").innerText();
                assertTrue(profileBody.contains("Your Profile"), "Normal user should reach the profile page after login");
                assertTrue(profileBody.contains(NORMAL_USER.email()), "Profile should show the normal user's email");
                assertFalse(profileBody.contains("Admin Login Required"),
                        "Normal profile login must not land on the finance-admin login page");

                normalPage.navigate(APP_URL + "/emit-coins");
                normalPage.waitForLoadState();
                String blockedAdminBody = normalPage.locator("body").innerText();
                assertTrue(blockedAdminBody.contains("Admin Login Required"),
                        "Normal user should be blocked from the finance-admin page");
                assertTrue(blockedAdminBody.contains(NORMAL_USER.email()),
                        "Blocked finance-admin page should show which normal user is signed in");
                assertFalse(blockedAdminBody.contains("Emit Coins"),
                        "Normal user must not see the admin coin emission form");
            }

            try (BrowserContext realAppLoginContext = browser.newContext(
                    new Browser.NewContextOptions().setJavaScriptEnabled(false))) {
                Page realAppLoginPage = realAppLoginContext.newPage();
                realAppLoginPage.navigate(APP_URL + "/auth/real-login?returnTo="
                        + URLEncoder.encode("http://localhost:5174/?auth-e2e=normal", StandardCharsets.UTF_8));
                completeKeycloakLogin(realAppLoginPage, NORMAL_USER);
                waitForUrlContaining(realAppLoginPage, "/auth/complete");

                String body = realAppLoginPage.locator("body").innerText();
                assertTrue(body.contains("Login complete"),
                        "Real app login should complete through /auth/complete for a normal user");
                assertFalse(realAppLoginPage.url().contains("/emit-coins"),
                        "Real app login must not route a normal user to /emit-coins");
                assertFalse(body.contains("Admin Login Required"),
                        "Real app login must not show the admin-only login page to a normal user");
            }

            try (BrowserContext adminContext = browser.newContext()) {
                Page adminPage = adminContext.newPage();

                adminPage.navigate(APP_URL + "/emit-coins");
                completeKeycloakLogin(adminPage, ADMIN_USER);
                waitForUrlContaining(adminPage, "/emit-coins");

                String adminBody = adminPage.locator("body").innerText();
                assertTrue(adminBody.contains("Finance Admin"),
                        "Admin user should reach the finance admin page");
                assertTrue(adminBody.contains("Emit Coins"),
                        "Admin user should see the coin emission form");
                assertTrue(adminBody.contains(ADMIN_USER.email()),
                        "Finance admin page should show the admin user's email");
                assertFalse(adminBody.contains("Admin Login Required"),
                        "Admin user should not be blocked by the finance-admin login page");
            }
        } finally {
            cleanupUser(NORMAL_USER);
            cleanupUser(ADMIN_USER);
        }
    }

    private static void waitForApplicationReady() throws Exception {
        URI profile = URI.create(APP_URL + "/register-form");
        long deadline = System.currentTimeMillis() + Duration.ofMinutes(2).toMillis();
        Exception lastException = null;
        int lastStatus = 0;

        while (System.currentTimeMillis() < deadline) {
            try {
                HttpResponse<String> response = HTTP.send(HttpRequest.newBuilder(profile).GET().build(),
                        HttpResponse.BodyHandlers.ofString());
                lastStatus = response.statusCode();
                if (lastStatus >= 200 && lastStatus < 400) {
                    return;
                }
            } catch (Exception exception) {
                lastException = exception;
            }

            Thread.sleep(3000);
        }

        throw new IllegalStateException("Timed out waiting for " + profile
                + " to become ready. Last status: " + lastStatus, lastException);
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

    private static void createVerifiedUserWithLevel(TestUser user) throws Exception {
        cleanupUser(user);
        registerThroughApi(user);
        markEmailVerified(user);
        configureWalledAccess(user);
    }

    private static void registerThroughApi(TestUser user) throws Exception {
        send(HttpRequest.newBuilder()
                .uri(URI.create(APP_URL + "/register"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("""
                        {
                          "userName": "%s",
                          "email": "%s",
                          "password": "%s",
                          "firstName": "Auth",
                          "lastName": "E2E"
                        }
                        """.formatted(jsonString(user.username()), jsonString(user.email()), jsonString(TEST_PASSWORD))))
                .build());
    }

    private static void markEmailVerified(TestUser user) throws Exception {
        send(HttpRequest.newBuilder()
                .uri(URI.create(APP_URL + "/test-admin/users/verify-email"))
                .header("Content-Type", "application/json")
                .header("X-Test-Cleanup-Token", TEST_ADMIN_TOKEN)
                .POST(HttpRequest.BodyPublishers.ofString("""
                        {"email":"%s"}
                        """.formatted(jsonString(user.email()))))
                .build());
    }

    private static void configureWalledAccess(TestUser user) throws Exception {
        send(HttpRequest.newBuilder()
                .uri(URI.create(APP_URL + "/test-admin/walled-access"))
                .header("Content-Type", "application/json")
                .header("X-Test-Cleanup-Token", TEST_ADMIN_TOKEN)
                .POST(HttpRequest.BodyPublishers.ofString("""
                        {
                          "email": "%s",
                          "userLevel": %d,
                          "resources": []
                        }
                        """.formatted(jsonString(user.email()), user.level())))
                .build());
    }

    private static void cleanupUser(TestUser user) throws Exception {
        send(HttpRequest.newBuilder()
                .uri(URI.create(APP_URL + "/test-admin/users"))
                .header("Content-Type", "application/json")
                .header("X-Test-Cleanup-Token", TEST_ADMIN_TOKEN)
                .method("DELETE", HttpRequest.BodyPublishers.ofString("""
                        {"email":"%s"}
                        """.formatted(jsonString(user.email()))))
                .build());
    }

    private static void completeKeycloakLogin(Page page, TestUser user) {
        long deadline = System.currentTimeMillis() + Duration.ofSeconds(90).toMillis();

        while (System.currentTimeMillis() < deadline) {
            if (page.locator("#username").isVisible()) {
                page.locator("#username").fill(user.username());
                page.locator("#password").fill(TEST_PASSWORD);
                page.locator("#kc-login").click();
                page.waitForLoadState();
                return;
            }

            String currentUrl = page.url();
            String body = page.locator("body").innerText();
            if (currentUrl.contains("/realms/") || body.contains("502 Bad Gateway")) {
                page.waitForTimeout(1000);
                page.reload();
                continue;
            }

            return;
        }

        throw new AssertionError("Timed out waiting for Keycloak login page. Current URL: "
                + page.url() + ". Body: " + page.locator("body").innerText());
    }

    private static void waitForUrlContaining(Page page, String expectedUrlFragment) {
        long deadline = System.currentTimeMillis() + Duration.ofSeconds(30).toMillis();

        while (System.currentTimeMillis() < deadline) {
            if (page.url().contains(expectedUrlFragment)) {
                return;
            }
            page.waitForTimeout(500);
        }

        throw new AssertionError("Expected URL to contain " + expectedUrlFragment
                + ". Current URL: " + page.url()
                + ". Body: " + page.locator("body").innerText());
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

    private static String send(HttpRequest request) throws Exception {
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

    private static String jsonString(String value) {
        return value
                .replace("\\", "\\\\")
                .replace("\"", "\\\"");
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

    private record TestUser(String username, String email, int level) {
    }
}
