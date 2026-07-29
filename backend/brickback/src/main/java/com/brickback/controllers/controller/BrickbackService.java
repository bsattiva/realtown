package com.brickback.controllers.controller;

import com.brickback.controllers.UserService;
import com.brickback.controllers.FinanceClient;
import com.brickback.controllers.controller.validation.RegisterRequest;
import com.brickback.utils.AuthHelper;
import com.brickback.utils.HttpHelper;
import jakarta.servlet.ServletException;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.json.JSONException;
import org.json.JSONObject;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import org.springframework.beans.factory.annotation.Value;
import static com.brickback.utils.HttpHelper.*;


@RestController
public class BrickbackService {

    @Value("${app.base-url}")
    private String baseUrl;

    private static final int INVALID_REQUESTED_USER_ID = Integer.MIN_VALUE;

    public static final String USER_NAME = "userName";
    public static final String PASSWORD = "password";

    private final UserService userService;
    private final FinanceClient financeClient;

    @Value("${finance.default-bank-id}")
    private String financeDefaultBankId;

    @Autowired
    public BrickbackService(UserService userService, FinanceClient financeClient) {
        this.userService = userService;
        this.financeClient = financeClient;
    }

    @GetMapping("/test")
    String getTest(HttpServletRequest request, HttpServletResponse response) {

        return "hello world!";
    }

    @RequestMapping(value = {"/walled", "/walled/**"}, method = {
            RequestMethod.GET,
            RequestMethod.POST,
            RequestMethod.PUT,
            RequestMethod.DELETE
    })
    void getWalled(HttpServletRequest request, HttpServletResponse response) throws IOException, ServletException {
        final var requestToForward = requestWithReusableBodyIfNeeded(request);
        final JSONObject emailStats = HttpHelper.getEmailFromRequest(requestToForward);
        final var userId = userService.findUserIdByEmail(emailStats.getString("email"));
        if (!canAccessRequestedUser(requestToForward, userId)) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        }

        final var resourceName = getResourceName(requestToForward);
        if (resourceName != null && !resourceName.isBlank()) {
            if (!AuthHelper.auth(resourceName, userId)) {
                response.sendError(HttpServletResponse.SC_FORBIDDEN);
                return;
            }

            requestToForward.getRequestDispatcher("/" + resourceName).forward(requestToForward, response);
            return;
        }

        emailStats.put("unlocked", HttpHelper.processLoginUnlockIfNeeded(requestToForward, this.userService));
        if (acceptsHtmlPage(requestToForward)) {
            response.sendRedirect("/profile");
            return;
        }

        response.setContentType("application/json");
        response.getWriter().write(emailStats.toString());
    }

    private static boolean acceptsHtmlPage(HttpServletRequest request) {
        String accept = request.getHeader("Accept");
        return accept != null
                && accept.contains("text/html")
                && !accept.contains("application/json");
    }

    private static HttpServletRequest requestWithReusableBodyIfNeeded(HttpServletRequest request) throws IOException {
        if (!hasJsonBody(request)) {
            return request;
        }

        return new ReusableBodyRequest(request);
    }

    private static boolean canAccessRequestedUser(HttpServletRequest request, int initiatorUserId) throws IOException {
        Integer requestedUserId = getRequestedUserId(request);
        if (requestedUserId == null || AuthHelper.getUserLevel(initiatorUserId) != 0) {
            return true;
        }

        return requestedUserId == initiatorUserId;
    }

    private static Integer getRequestedUserId(HttpServletRequest request) throws IOException {
        String userIdParameter = request.getParameter("userId");
        if (userIdParameter != null && !userIdParameter.isBlank()) {
            return parseUserId(userIdParameter);
        }

        if (!hasJsonBody(request)) {
            return null;
        }

        String body = readRequestBody(request);
        if (body.isBlank()) {
            return null;
        }

        JSONObject jsonBody;
        try {
            jsonBody = new JSONObject(body);
        } catch (JSONException e) {
            return null;
        }
        if (!jsonBody.has("userId")) {
            return null;
        }

        Object userId = jsonBody.get("userId");
        return parseUserId(String.valueOf(userId));
    }

    private static Integer parseUserId(String userId) {
        try {
            return Integer.parseInt(userId);
        } catch (NumberFormatException e) {
            return INVALID_REQUESTED_USER_ID;
        }
    }

    private static boolean hasJsonBody(HttpServletRequest request) {
        String contentType = request.getContentType();
        return contentType != null && contentType.toLowerCase().contains("application/json");
    }

    private static String readRequestBody(HttpServletRequest request) throws IOException {
        StringBuilder body = new StringBuilder();
        try (BufferedReader reader = request.getReader()) {
            String line;
            while ((line = reader.readLine()) != null) {
                body.append(line);
            }
        }
        return body.toString();
    }

    private static String getResourceName(HttpServletRequest request) {
        String resourceName = request.getParameter("resource");
        if (resourceName == null || resourceName.isBlank()) {
            String contextPath = request.getContextPath() == null ? "" : request.getContextPath();
            String prefix = contextPath + "/walled/";
            String uri = request.getRequestURI();
            if (uri.startsWith(prefix) && uri.length() > prefix.length()) {
                resourceName = URLDecoder.decode(uri.substring(prefix.length()), StandardCharsets.UTF_8);
            }
        }

        if (resourceName == null) {
            return null;
        }

        return resourceName.replaceAll("^/+", "");
    }

    private static final class ReusableBodyRequest extends HttpServletRequestWrapper {
        private final byte[] body;

        private ReusableBodyRequest(HttpServletRequest request) throws IOException {
            super(request);
            this.body = readRequestBody(request).getBytes(StandardCharsets.UTF_8);
        }

        @Override
        public ServletInputStream getInputStream() {
            ByteArrayInputStream byteArrayInputStream = new ByteArrayInputStream(body);
            return new ServletInputStream() {
                @Override
                public boolean isFinished() {
                    return byteArrayInputStream.available() == 0;
                }

                @Override
                public boolean isReady() {
                    return true;
                }

                @Override
                public void setReadListener(ReadListener readListener) {
                }

                @Override
                public int read() {
                    return byteArrayInputStream.read();
                }
            };
        }

        @Override
        public BufferedReader getReader() {
            return new BufferedReader(new InputStreamReader(getInputStream(), StandardCharsets.UTF_8));
        }
    }

    @PostMapping("/register")
    public ResponseEntity<String> register(@Valid @RequestBody RegisterRequest request, BindingResult bindingResult) {
        System.out.println("=== HIT POST /register ===");
        System.out.println("BASE URL = " + baseUrl);
        var token = HttpHelper.getAuthToken();

        var syncCode = HttpHelper.syncUser(request.getUserName(), request.getFirstName(), request.getLastName(),
                request.getEmail(), request.getPassword(), token);
        if (syncCode == HttpServletResponse.SC_CONFLICT) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body("User exists with same username or email");
        }
        if (syncCode < 200 || syncCode >= 300) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body("Keycloak user creation failed with status " + syncCode);
        }

        var keycloakUserId = findUserIdWithUserName(request.getUserName(), token);
        if (keycloakUserId == null) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body("Keycloak user was created but could not be found");
        }

        var verifyEmailCode = sendVerifyEmail(keycloakUserId, token);
        if (verifyEmailCode < 200 || verifyEmailCode >= 300) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .body("Verification email failed with status " + verifyEmailCode);
        }

        var userUuid = userService.saveUser(request);
        financeClient.grantResidentialWelcomePackage(
                new FinanceClient.ResidentialWelcomePackageRequest(
                        financeDefaultBankId,
                        userUuid,
                        userUuid
                )
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(Integer.toString(syncCode));
    }


}
