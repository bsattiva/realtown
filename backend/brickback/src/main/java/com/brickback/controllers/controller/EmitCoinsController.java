package com.brickback.controllers.controller;

import com.brickback.controllers.FinanceClient;
import com.brickback.controllers.UserService;
import com.brickback.utils.AuthHelper;
import com.brickback.utils.HttpHelper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class EmitCoinsController {
    public static final String ADMIN_LOGIN_SESSION_KEY = "brickbackAdminLogin";
    private static final int SUPER_ADMIN_LEVEL = 9999;

    private final UserService userService;
    private final FinanceClient financeClient;

    @Value("${app.base-url}")
    private String baseUrl;

    @Value("${spring.security.oauth2.client.provider.keycloak.authorization-uri}")
    private String keycloakAuthorizationUri;

    @Value("${finance.default-bank-id:central-bank}")
    private String financeDefaultBankId;

    public EmitCoinsController(UserService userService, FinanceClient financeClient) {
        this.userService = userService;
        this.financeClient = financeClient;
    }

    @GetMapping("/emit-coins")
    public String showEmitCoins(HttpServletRequest request, Model model) throws Exception {
        SuperAdmin superAdmin = currentSuperAdmin(request);
        if (superAdmin == null) {
            model.addAttribute("email", HttpHelper.getEmailFromRequest(request).optString("email", ""));
            return "emit-coins-login";
        }

        model.addAttribute("email", superAdmin.email());
        return "emit-coins";
    }

    @PostMapping(value = "/emit-coins/admin-login", produces = MediaType.TEXT_HTML_VALUE)
    @ResponseBody
    public String adminLogin(HttpServletRequest request, HttpServletResponse response) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        new SecurityContextLogoutHandler().logout(request, response, authentication);
        request.getSession(true).setAttribute(ADMIN_LOGIN_SESSION_KEY, Boolean.TRUE);
        String keycloakBaseUrl = keycloakAuthorizationUri.substring(0, keycloakAuthorizationUri.indexOf("/realms/"));
        String logoutUrl = keycloakBaseUrl + "/realms/dev/protocol/openid-connect/logout";

        return """
                <!DOCTYPE html>
                <html>
                <head>
                  <meta charset="UTF-8">
                  <title>Admin login</title>
                </head>
                <body>
                  <p>Signing out current user...</p>
                  <iframe src="%s" style="width:0;height:0;border:0;position:absolute" aria-hidden="true"></iframe>
                  <script>
                    window.setTimeout(() => window.location.replace("/emit-coins"), 800);
                  </script>
                  <p><a href="/emit-coins">Continue to admin login</a></p>
                </body>
                </html>
                """.formatted(escapeHtmlAttribute(logoutUrl));
    }

    @PostMapping("/emit-coins")
    public String requestEmission(
            HttpServletRequest request,
            @RequestParam("amount") long amount,
            RedirectAttributes redirectAttributes
    ) throws Exception {
        if (amount <= 0) {
            redirectAttributes.addFlashAttribute("error", "Amount must be greater than zero.");
            return "redirect:/emit-coins";
        }

        SuperAdmin superAdmin = requireSuperAdmin(request);
        FinanceClient.EmissionRequestCreateResponse response = financeClient.createEmissionRequest(
                new FinanceClient.EmissionRequestCreateRequest(
                        amount,
                        superAdmin.userId(),
                        superAdmin.userUuid(),
                        superAdmin.email(),
                        baseUrl + "/emit-coins/cancel"
                )
        );

        redirectAttributes.addFlashAttribute(
                "message",
                "Emission request " + response.id() + " queued for " + response.amount() + " coins. Check email to cancel before " + response.executeAfter() + "."
        );
        return "redirect:/emit-coins";
    }

    @PostMapping("/emit-coins/user-grant")
    public String grantUserMoney(
            HttpServletRequest request,
            @RequestParam("targetEmail") String targetEmail,
            @RequestParam("amount") long amount,
            RedirectAttributes redirectAttributes
    ) throws Exception {
        if (targetEmail == null || targetEmail.isBlank()) {
            redirectAttributes.addFlashAttribute("grantError", "Target user email is required.");
            return "redirect:/emit-coins?tab=user-grant";
        }
        if (amount <= 0) {
            redirectAttributes.addFlashAttribute("grantError", "Amount must be greater than zero.");
            return "redirect:/emit-coins?tab=user-grant";
        }

        SuperAdmin superAdmin = requireSuperAdmin(request);
        String normalizedTargetEmail = targetEmail.toLowerCase().trim();
        UUID targetUserUuid;
        try {
            targetUserUuid = userService.findUserUuidByEmail(normalizedTargetEmail);
        } catch (IllegalArgumentException ex) {
            redirectAttributes.addFlashAttribute("grantError", "User not found: " + normalizedTargetEmail);
            return "redirect:/emit-coins?tab=user-grant";
        }

        FinanceClient.AdminCentralBankGrantResponse response = financeClient.grantCentralBankMoneyToUser(
                new FinanceClient.AdminCentralBankGrantRequest(
                        financeDefaultBankId,
                        targetUserUuid,
                        amount,
                        superAdmin.userUuid()
                )
        );

        redirectAttributes.addFlashAttribute(
                "grantMessage",
                "Added " + response.amountUnits() + " coins to " + normalizedTargetEmail
                        + ". New balance: " + response.userBalanceUnits()
                        + ". Transaction: " + response.transactionId() + "."
        );
        return "redirect:/emit-coins?tab=user-grant";
    }

    @GetMapping("/emit-coins/cancel")
    public String cancelEmission(
            @RequestParam("requestId") UUID requestId,
            @RequestParam("token") String token,
            Model model
    ) {
        FinanceClient.EmissionCancelResponse response = financeClient.cancelEmissionRequest(requestId, token);
        model.addAttribute("requestId", response.id());
        model.addAttribute("status", response.status());
        model.addAttribute("cancelledAt", response.cancelledAt());
        return "emit-coins-cancelled";
    }

    private SuperAdmin requireSuperAdmin(HttpServletRequest request) throws Exception {
        SuperAdmin superAdmin = currentSuperAdmin(request);
        if (superAdmin == null) {
            throw new IllegalStateException("Super-admin login required");
        }
        return superAdmin;
    }

    private SuperAdmin currentSuperAdmin(HttpServletRequest request) throws Exception {
        String email = HttpHelper.getEmailFromRequest(request).getString("email");
        int userId = userService.findUserIdByEmail(email);
        if (AuthHelper.getUserLevel(userId) < SUPER_ADMIN_LEVEL) {
            return null;
        }

        return new SuperAdmin(email, userId, userService.findUserUuidByEmail(email));
    }

    private record SuperAdmin(String email, int userId, UUID userUuid) {
    }

    private static String escapeHtmlAttribute(String value) {
        return value
                .replace("&", "&amp;")
                .replace("\"", "&quot;")
                .replace("<", "&lt;")
                .replace(">", "&gt;");
    }
}
