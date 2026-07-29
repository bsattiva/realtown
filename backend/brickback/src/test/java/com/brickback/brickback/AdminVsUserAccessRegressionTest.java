package com.brickback.brickback;

import com.brickback.controllers.FinanceClient;
import com.brickback.controllers.AuthFlowController;
import com.brickback.controllers.SecurityConfig;
import com.brickback.controllers.UserService;
import com.brickback.controllers.controller.BrickbackService;
import com.brickback.controllers.controller.EmitCoinsController;
import com.brickback.controllers.controller.FinanceProfileController;
import com.brickback.utils.AuthHelper;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(
        controllers = {
                BrickbackService.class,
                EmitCoinsController.class,
                FinanceProfileController.class
        },
        properties = {
                "app.base-url=http://localhost:8082",
                "finance.default-bank-id=central-bank",
                "spring.security.oauth2.client.provider.keycloak.authorization-uri=http://localhost:8084/realms/dev/protocol/openid-connect/auth"
        }
)
@Import({SecurityConfig.class, AuthHelper.class})
class AdminVsUserAccessRegressionTest {
    private static final String USER_EMAIL = "normal@example.test";
    private static final String ADMIN_EMAIL = "admin@example.test";
    private static final UUID USER_UUID = UUID.fromString("00000000-0000-0000-0000-000000000010");
    private static final UUID ADMIN_UUID = UUID.fromString("00000000-0000-0000-0000-000000009999");

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private UserService userService;

    @MockBean
    private FinanceClient financeClient;

    @MockBean
    private JdbcTemplate jdbcTemplate;

    @MockBean
    private ClientRegistrationRepository clientRegistrationRepository;

    @Test
    void normalUserCanSeeProfile() throws Exception {
        arrangeUser(USER_EMAIL, 10, USER_UUID, 0);
        when(financeClient.accountSummary("central-bank", USER_UUID)).thenReturn(summary(USER_UUID, 75));

        mockMvc.perform(get("/profile").with(verifiedOidcUser(USER_EMAIL)))
                .andExpect(status().isOk())
                .andExpect(view().name("profile"))
                .andExpect(model().attribute("email", USER_EMAIL))
                .andExpect(model().attribute("ownerUuid", USER_UUID))
                .andExpect(content().string(containsString("brickback-finance-balance-updated")))
                .andExpect(content().string(containsString("http://localhost:18080")))
                .andExpect(content().string(containsString("publishBalanceUpdate(root?.dataset.balance)")));
    }

    @Test
    void normalUserCannotSeeAdminMintingPage() throws Exception {
        arrangeUser(USER_EMAIL, 10, USER_UUID, 0);

        mockMvc.perform(get("/emit-coins").with(verifiedOidcUser(USER_EMAIL)))
                .andExpect(status().isOk())
                .andExpect(view().name("emit-coins-login"))
                .andExpect(model().attribute("email", USER_EMAIL))
                .andExpect(content().string(containsString("Admin Login Required")));
    }

    @Test
    void adminCanSeeAdminMintingPage() throws Exception {
        arrangeUser(ADMIN_EMAIL, 9999, ADMIN_UUID, 9999);

        mockMvc.perform(get("/emit-coins").with(verifiedOidcUser(ADMIN_EMAIL)))
                .andExpect(status().isOk())
                .andExpect(view().name("emit-coins"))
                .andExpect(model().attribute("email", ADMIN_EMAIL));
    }

    @Test
    void normalHtmlLoginFallbackGoesToProfileNotAdminMinting() throws Exception {
        arrangeUser(USER_EMAIL, 10, USER_UUID, 0);

        mockMvc.perform(get("/walled")
                        .accept("text/html")
                        .with(verifiedOidcUser(USER_EMAIL)))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/profile"));
    }

    @Test
    void deployedLocalFrontendOriginCanReturnFromAuthAndFetchFinanceWithCredentials() throws Exception {
        assertTrue(AuthFlowController.isAllowedReturnTo("http://localhost:18080/?auth=done"));

        mockMvc.perform(options("/finance/me")
                        .header("Origin", "http://localhost:18080")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:18080"))
                .andExpect(header().string("Access-Control-Allow-Credentials", "true"));
    }

    private void arrangeUser(String email, int userId, UUID userUuid, int accessLevel) {
        when(userService.findUserIdByEmail(email)).thenReturn(userId);
        when(userService.findUserUuidByEmail(email)).thenReturn(userUuid);
        when(userService.unlockUser(email)).thenReturn(false);
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), any(Object[].class))).thenReturn(accessLevel);
    }

    private static FinanceClient.FinanceAccountSummaryResponse summary(UUID userUuid, long balance) {
        return new FinanceClient.FinanceAccountSummaryResponse(
                "central-bank",
                UUID.fromString("10000000-0000-0000-0000-000000000000"),
                userUuid,
                balance,
                true,
                75
        );
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor verifiedOidcUser(String email) {
        return oidcLogin().idToken(token -> token
                .claim("email", email)
                .claim("email_verified", true));
    }
}
