package com.brickback.controllers.controller;

import com.brickback.controllers.FinanceClient;
import com.brickback.controllers.AuthFlowController;
import com.brickback.controllers.UserService;
import com.brickback.utils.HttpHelper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Positive;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.client.RestClientResponseException;

@Controller
public class FinanceProfileController {
    private final UserService userService;
    private final FinanceClient financeClient;
    private final String keycloakBrowserUrl;

    @Value("${finance.default-bank-id}")
    private String financeDefaultBankId;

    public FinanceProfileController(
            UserService userService,
            FinanceClient financeClient,
            @Value("${spring.security.oauth2.client.provider.keycloak.authorization-uri}") String authorizationUri
    ) {
        this.userService = userService;
        this.financeClient = financeClient;
        this.keycloakBrowserUrl = authorizationUri
                .replace("/realms/dev/protocol/openid-connect/auth", "");
    }

    @GetMapping("/finance/me")
    @ResponseBody
    public FinanceClient.FinanceAccountSummaryResponse me(HttpServletRequest request) throws Exception {
        UUID userUuid = currentUserUuid(request);
        return financeClient.accountSummary(financeDefaultBankId, userUuid);
    }

    @GetMapping("/profile")
    public String profile(HttpServletRequest request, Model model) throws Exception {
        String email = HttpHelper.getEmailFromRequest(request).getString("email");
        UUID userUuid = userService.findUserUuidByEmail(email);
        FinanceClient.FinanceAccountSummaryResponse summary = financeClient.accountSummary(financeDefaultBankId, userUuid);

        model.addAttribute("email", email);
        model.addAttribute("ownerUuid", userUuid);
        model.addAttribute("bankId", financeDefaultBankId);
        model.addAttribute("summary", summary);
        model.addAttribute("returnTo", "http://localhost:5174/");
        return "profile";
    }

    @PostMapping("/profile/cash")
    @ResponseBody
    public ResponseEntity<?> createCash(@Valid @RequestBody ProfileCashCreateRequest cashRequest,
                                        HttpServletRequest request) throws Exception {
        UUID userUuid = currentUserUuid(request);
        try {
            return ResponseEntity.ok(financeClient.createCash(new FinanceClient.CashCreateRequest(
                    financeDefaultBankId,
                    userUuid,
                    cashRequest.amountUnits(),
                    userUuid
            )));
        } catch (RestClientResponseException ex) {
            return financeError(ex);
        }
    }

    @PostMapping("/profile/cash/consolidate")
    @ResponseBody
    public ResponseEntity<?> consolidateCash(
            @Valid @RequestBody ProfileCashConsolidateRequest cashRequest,
            HttpServletRequest request
    ) throws Exception {
        UUID userUuid = currentUserUuid(request);
        try {
            return ResponseEntity.ok(financeClient.consolidateCash(new FinanceClient.CashConsolidateRequest(
                    financeDefaultBankId,
                    cashRequest.cashCodes(),
                    cashRequest.amountUnits(),
                    userUuid
            )));
        } catch (RestClientResponseException ex) {
            return financeError(ex);
        }
    }

    @PostMapping("/profile/cash/status")
    @ResponseBody
    public ResponseEntity<?> cashStatus(@Valid @RequestBody ProfileCashStatusRequest cashRequest) {
        try {
            return ResponseEntity.ok(financeClient.cashStatus(new FinanceClient.CashStatusRequest(
                    financeDefaultBankId,
                    cashRequest.cashCodes()
            )));
        } catch (RestClientResponseException ex) {
            return financeError(ex);
        }
    }

    @PostMapping(value = "/profile/delete-account", produces = MediaType.TEXT_HTML_VALUE)
    @ResponseBody
    public ResponseEntity<String> deleteAccount(@RequestParam(value = "returnTo", required = false) String returnTo,
                                                HttpServletRequest request,
                                                HttpServletResponse response) throws Exception {
        String email = HttpHelper.getEmailFromRequest(request).getString("email");
        UUID userUuid = userService.findUserUuidByEmail(email);
        try {
            financeClient.reclaimResidentialWelcomePackageForAccountDeletion(
                    new FinanceClient.AccountDeletionReclaimRequest(
                            financeDefaultBankId,
                            userUuid,
                            userUuid
                    )
            );
        } catch (RestClientResponseException ex) {
            return ResponseEntity.status(ex.getStatusCode())
                    .contentType(MediaType.TEXT_HTML)
                    .body(deletionBlockedPage(ex.getResponseBodyAsString()));
        }

        userService.deleteUserByEmail(email);

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        new SecurityContextLogoutHandler().logout(request, response, authentication);

        String safeReturnTo = AuthFlowController.isAllowedReturnTo(returnTo) ? returnTo : "http://localhost:5174/";
        String targetOrigin = originOf(safeReturnTo);
        String logoutCompleteUrl = "/auth/logout-complete?returnTo=" + urlEncode(safeReturnTo);

        String page = """
                <!DOCTYPE html>
                <html>
                <head>
                  <meta charset="UTF-8">
                  <title>Account deleted</title>
                </head>
                <body>
                  <p>Account deleted. Signing out...</p>
                  <script>
                    const targetOrigin = "%s";
                    if (window.opener && !window.opener.closed) {
                      window.opener.postMessage({ type: "brickback-logout-complete" }, targetOrigin);
                      window.setTimeout(() => window.close(), 900);
                    } else {
                      window.location.replace("%s");
                    }
                  </script>
                  <p><a href="%s">Return to Real Browser World</a></p>
                </body>
                </html>
                """.formatted(toJsString(targetOrigin), toJsString(logoutCompleteUrl), escapeHtmlAttribute(safeReturnTo));
        return ResponseEntity.ok()
                .contentType(MediaType.TEXT_HTML)
                .body(page);
    }

    @PostMapping(value = "/profile/reset-welcome-test", produces = MediaType.TEXT_HTML_VALUE)
    @ResponseBody
    public ResponseEntity<String> resetWelcomeTest(@RequestParam(value = "returnTo", required = false) String returnTo,
                                                   HttpServletRequest request,
                                                   HttpServletResponse response) throws Exception {
        String email = HttpHelper.getEmailFromRequest(request).getString("email");
        userService.lockLatestUserForWelcomeTest(email);

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        new SecurityContextLogoutHandler().logout(request, response, authentication);

        String safeReturnTo = AuthFlowController.isAllowedReturnTo(returnTo) ? returnTo : "http://localhost:5174/";
        String targetOrigin = originOf(safeReturnTo);
        String logoutCompleteUrl = "/auth/logout-complete?returnTo=" + urlEncode(safeReturnTo);

        String page = """
                <!DOCTYPE html>
                <html>
                <head>
                  <meta charset="UTF-8">
                  <title>Welcome test reset</title>
                </head>
                <body>
                  <p>Welcome test reset. Signing out...</p>
                  <script>
                    const targetOrigin = "%s";
                    if (window.opener && !window.opener.closed) {
                      window.opener.postMessage({ type: "brickback-logout-complete" }, targetOrigin);
                      window.setTimeout(() => window.close(), 900);
                    } else {
                      window.location.replace("%s");
                    }
                  </script>
                  <p><a href="%s">Return to Real Browser World</a></p>
                </body>
                </html>
                """.formatted(toJsString(targetOrigin), toJsString(logoutCompleteUrl), escapeHtmlAttribute(safeReturnTo));
        return ResponseEntity.ok()
                .contentType(MediaType.TEXT_HTML)
                .body(page);
    }

    private UUID currentUserUuid(HttpServletRequest request) throws Exception {
        String email = HttpHelper.getEmailFromRequest(request).getString("email");
        return userService.findUserUuidByEmail(email);
    }

    private static ResponseEntity<Map<String, String>> financeError(RestClientResponseException ex) {
        String body = ex.getResponseBodyAsString();
        String message = extractErrorMessage(body);
        return ResponseEntity.status(ex.getStatusCode())
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("error", message));
    }

    private static String extractErrorMessage(String body) {
        if (body == null || body.isBlank()) {
            return "Finance request failed";
        }
        try {
            org.json.JSONObject json = new org.json.JSONObject(body);
            return json.optString("error", body);
        } catch (org.json.JSONException ex) {
            return body;
        }
    }

    public record ProfileCashCreateRequest(@Positive long amountUnits) {
    }

    public record ProfileCashConsolidateRequest(
            @NotEmpty List<String> cashCodes,
            @Positive long amountUnits
    ) {
    }

    public record ProfileCashStatusRequest(
            @NotEmpty List<String> cashCodes
    ) {
    }

    private static String originOf(String url) {
        try {
            java.net.URI uri = new java.net.URI(url);
            int port = uri.getPort();
            return uri.getScheme() + "://" + uri.getHost() + (port >= 0 ? ":" + port : "");
        } catch (java.net.URISyntaxException ex) {
            return "http://localhost:5174";
        }
    }

    private static String deletionBlockedPage(String reason) {
        return """
                <!DOCTYPE html>
                <html>
                <head>
                  <meta charset="UTF-8">
                  <title>Account deletion blocked</title>
                </head>
                <body>
                  <h1>Account deletion blocked</h1>
                  <p>The account was not deleted because its residential welcome package cannot be reclaimed.</p>
                  <pre>%s</pre>
                  <p><a href="/profile">Back to profile</a></p>
                </body>
                </html>
                """.formatted(escapeHtmlAttribute(reason));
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

    private static String urlEncode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
