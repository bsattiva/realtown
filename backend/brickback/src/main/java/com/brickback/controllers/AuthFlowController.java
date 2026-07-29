package com.brickback.controllers;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.UUID;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

import static com.brickback.utils.HttpHelper.getEmailFromRequest;

@Controller
public class AuthFlowController {
    public static final String RETURN_TO_SESSION_KEY = "brickbackReturnTo";
    private static final String DEFAULT_RETURN_TO = "http://localhost:5174/?develop=quarter";

    private static final Set<String> ALLOWED_RETURN_ORIGINS = Set.of(
            "http://localhost:5174",
            "http://127.0.0.1:5174",
            "http://localhost:5173",
            "http://127.0.0.1:5173",
            "http://localhost:5175",
            "http://127.0.0.1:5175",
            "http://localhost:18080",
            "http://127.0.0.1:18080"
    );

    private final String keycloakBrowserUrl;
    private final UserService userService;
    private final FinanceClient financeClient;
    private final String financeDefaultBankId;
    private final String appBaseUrl;
    private final String clientId;

    public AuthFlowController(
            @Value("${spring.security.oauth2.client.provider.keycloak.authorization-uri}") String authorizationUri,
            UserService userService,
            FinanceClient financeClient,
            @Value("${finance.default-bank-id}") String financeDefaultBankId,
            @Value("${app.base-url}") String appBaseUrl,
            @Value("${spring.security.oauth2.client.registration.keycloak.client-id}") String clientId
    ) {
        this.keycloakBrowserUrl = authorizationUri
                .replace("/realms/dev/protocol/openid-connect/auth", "");
        this.userService = userService;
        this.financeClient = financeClient;
        this.financeDefaultBankId = financeDefaultBankId;
        this.appBaseUrl = absoluteHttpUrl(appBaseUrl);
        this.clientId = clientId;
    }

    @GetMapping("/auth/real-login")
    public void startRealLogin(@RequestParam(value = "returnTo", required = false) String returnTo,
                               HttpServletRequest request,
                               HttpServletResponse response) throws IOException {
        saveReturnTo(request.getSession(), returnTo);
        response.sendRedirect("/oauth2/authorization/keycloak");
    }

    @GetMapping(value = "/auth/complete", produces = MediaType.TEXT_HTML_VALUE)
    @ResponseBody
    public String completeRealLogin(HttpServletRequest request) {
        String returnTo = (String) request.getSession().getAttribute(RETURN_TO_SESSION_KEY);
        request.getSession().removeAttribute(RETURN_TO_SESSION_KEY);

        String safeReturnTo = isAllowedReturnTo(returnTo) ? returnTo : DEFAULT_RETURN_TO;
        String targetOrigin = originOf(safeReturnTo);
        String jsReturnTo = toJsString(safeReturnTo);
        String jsOrigin = toJsString(targetOrigin);
        String htmlReturnTo = escapeHtmlAttribute(safeReturnTo);
        LoginWelcome loginWelcome = loginWelcome(request);

        return """
                <!DOCTYPE html>
                <html>
                <head>
                  <meta charset="UTF-8">
                  <title>Brickback login complete</title>
                </head>
                <body>
                  <p>Login complete. Returning to Real Browser World...</p>
                  <script>
                    const returnTo = "%s";
                    const targetOrigin = "%s";
                    if (window.opener && !window.opener.closed) {
                      window.opener.postMessage({
                        type: "brickback-login-complete",
                        returnTo,
                        firstVerifiedLogin: %s,
                        ownerUuid: "%s",
                        balanceUnits: %d,
                        residentialWelcomePackageGranted: %s,
                        residentialWelcomePackageUnits: %d,
                        showResidencyWelcome: %s
                      }, targetOrigin);
                      window.close();
                    } else {
                      window.location.replace(returnTo);
                    }
                  </script>
                  <p><a href="%s">Return to Real Browser World</a></p>
                </body>
                </html>
                """.formatted(
                jsReturnTo,
                jsOrigin,
                loginWelcome.firstVerifiedLogin(),
                toJsString(loginWelcome.ownerUuid()),
                loginWelcome.balanceUnits(),
                loginWelcome.residentialWelcomePackageGranted(),
                loginWelcome.residentialWelcomePackageUnits(),
                loginWelcome.showResidencyWelcome(),
                htmlReturnTo
        );
    }

    @GetMapping(value = "/auth/email-verification-required", produces = MediaType.TEXT_HTML_VALUE)
    @ResponseBody
    public String emailVerificationRequired(@RequestParam(value = "returnTo", required = false) String returnTo) {
        String safeReturnTo = isAllowedReturnTo(returnTo) ? returnTo : DEFAULT_RETURN_TO;
        String targetOrigin = originOf(safeReturnTo);
        String logoutUrl = keycloakBrowserUrl + "/realms/dev/protocol/openid-connect/logout"
                + "?client_id=" + urlEncode(clientId);

        return """
                <!DOCTYPE html>
                <html>
                <head>
                  <meta charset="UTF-8">
                  <title>Email verification required</title>
                </head>
                <body>
                  <p>Please verify your email before logging in.</p>
                  <iframe src="%s" style="width:0;height:0;border:0;position:absolute" aria-hidden="true"></iframe>
                  <script>
                    const targetOrigin = "%s";
                    if (window.opener && !window.opener.closed) {
                      window.opener.postMessage({
                        type: "brickback-login-blocked",
                        reason: "email-not-verified"
                      }, targetOrigin);
                      window.setTimeout(() => window.close(), 900);
                    }
                  </script>
                </body>
                </html>
                """.formatted(
                escapeHtmlAttribute(logoutUrl),
                toJsString(targetOrigin)
        );
    }

    @GetMapping(value = "/auth/real-logout", produces = MediaType.TEXT_HTML_VALUE)
    @ResponseBody
    public String logoutRealUser(@RequestParam(value = "returnTo", required = false) String returnTo,
                                 HttpServletRequest request,
                                 HttpServletResponse response) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        String idToken = idToken(authentication);
        new SecurityContextLogoutHandler().logout(request, response, authentication);

        String safeReturnTo = isAllowedReturnTo(returnTo) ? returnTo : DEFAULT_RETURN_TO;
        String targetOrigin = originOf(safeReturnTo);
        String postLogoutRedirectUri = appBaseUrl + "/auth/logout-complete";
        String logoutUrl = keycloakBrowserUrl + "/realms/dev/protocol/openid-connect/logout"
                + "?client_id=" + urlEncode(clientId)
                + "&post_logout_redirect_uri=" + urlEncode(postLogoutRedirectUri);
        if (idToken != null && !idToken.isBlank()) {
            logoutUrl += "&id_token_hint=" + urlEncode(idToken);
        }

        return """
                <!DOCTYPE html>
                <html>
                <head>
                  <meta charset="UTF-8">
                  <title>Brickback logout complete</title>
                </head>
                <body>
                  <p>Signing out...</p>
                  <script>
                    const targetOrigin = "%s";
                    if (window.opener && !window.opener.closed) {
                      window.opener.postMessage({ type: "brickback-logout-started" }, targetOrigin);
                    }
                    window.location.replace("%s");
                  </script>
                  <p><a href="%s">Continue signing out</a></p>
                </body>
                </html>
                """.formatted(
                toJsString(targetOrigin),
                toJsString(logoutUrl),
                escapeHtmlAttribute(logoutUrl)
        );
    }

    @GetMapping(value = "/auth/logout-complete", produces = MediaType.TEXT_HTML_VALUE)
    @ResponseBody
    public String logoutComplete(@RequestParam(value = "returnTo", required = false) String returnTo) {
        String safeReturnTo = isAllowedReturnTo(returnTo) ? returnTo : DEFAULT_RETURN_TO;
        String targetOrigin = originOf(safeReturnTo);

        return """
                <!DOCTYPE html>
                <html>
                <head>
                  <meta charset="UTF-8">
                  <title>Brickback logout complete</title>
                </head>
                <body>
                  <p>Signed out.</p>
                  <script>
                    const targetOrigin = "%s";
                    if (window.opener && !window.opener.closed) {
                      window.opener.postMessage({ type: "brickback-logout-complete" }, targetOrigin);
                      window.setTimeout(() => window.close(), 500);
                    } else {
                      window.location.replace("%s");
                    }
                  </script>
                  <p><a href="%s">Return to Real Browser World</a></p>
                </body>
                </html>
                """.formatted(
                toJsString(targetOrigin),
                toJsString(safeReturnTo),
                escapeHtmlAttribute(safeReturnTo)
        );
    }

    private static void saveReturnTo(HttpSession session, String returnTo) {
        if (isAllowedReturnTo(returnTo)) {
            session.setAttribute(RETURN_TO_SESSION_KEY, returnTo);
        }
    }

    public static boolean isAllowedReturnTo(String returnTo) {
        try {
            URI uri = new URI(returnTo);
            String origin = originOf(uri);
            return ALLOWED_RETURN_ORIGINS.contains(origin);
        } catch (NullPointerException | URISyntaxException ex) {
            return false;
        }
    }

    private static String originOf(String url) {
        try {
            return originOf(new URI(url));
        } catch (URISyntaxException ex) {
            return "http://localhost:5174";
        }
    }

    private static String originOf(URI uri) {
        int port = uri.getPort();
        return uri.getScheme() + "://" + uri.getHost() + (port >= 0 ? ":" + port : "");
    }

    private static String absoluteHttpUrl(String url) {
        if (url == null || url.isBlank()) {
            return "http://localhost:8082";
        }
        String trimmed = withoutTrailingSlash(url.trim());
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return trimmed;
        }
        return "http://" + trimmed;
    }

    private static String withoutTrailingSlash(String url) {
        String normalized = url;
        while (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        return normalized;
    }

    private static String toJsString(String value) {
        return value
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("<", "\\u003c")
                .replace(">", "\\u003e")
                .replace("&", "\\u0026");
    }

    private static String escapeHtmlAttribute(String value) {
        return value
                .replace("&", "&amp;")
                .replace("\"", "&quot;")
                .replace("<", "&lt;")
                .replace(">", "&gt;");
    }

    private static String idToken(Authentication authentication) {
        if (authentication != null && authentication.getPrincipal() instanceof OidcUser oidcUser) {
            return oidcUser.getIdToken().getTokenValue();
        }
        return null;
    }

    private static String urlEncode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private LoginWelcome loginWelcome(HttpServletRequest request) {
        try {
            var emailStats = getEmailFromRequest(request);
            String email = emailStats.optString("email", "");
            boolean verified = emailStats.optBoolean("verified", false);
            boolean firstVerifiedLogin = verified && userService.unlockUser(email);
            UUID userUuid = userService.findUserUuidByEmail(email);
            FinanceClient.FinanceAccountSummaryResponse summary =
                    financeClient.accountSummary(financeDefaultBankId, userUuid);
            boolean showResidencyWelcome = firstVerifiedLogin && summary.residentialWelcomePackageGranted();
            return new LoginWelcome(
                    firstVerifiedLogin,
                    userUuid.toString(),
                    summary.balanceUnits(),
                    summary.residentialWelcomePackageGranted(),
                    summary.residentialWelcomePackageUnits(),
                    showResidencyWelcome
            );
        } catch (Exception ex) {
            return LoginWelcome.empty();
        }
    }

    private record LoginWelcome(
            boolean firstVerifiedLogin,
            String ownerUuid,
            long balanceUnits,
            boolean residentialWelcomePackageGranted,
            long residentialWelcomePackageUnits,
            boolean showResidencyWelcome
    ) {
        private static LoginWelcome empty() {
            return new LoginWelcome(false, "", 0, false, 0, false);
        }
    }
}
