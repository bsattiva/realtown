package com.brickback.utils;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.Map;

import com.brickback.controllers.ErrorService;
import com.brickback.controllers.UserService;
import com.brickback.http.ApiServiceHolder;
import com.brickback.repository.ErrorRepository;
import com.brickback.repository.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.json.JSONArray;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;


public class HttpHelper {




    public static JSONObject getJsonFromRequest(HttpServletRequest request) throws IOException {
        var jsonBuffer = new StringBuilder();
        String line;
        try (BufferedReader reader = request.getReader()) {
            while ((line = reader.readLine()) != null) {
                jsonBuffer.append(line);
            }
        }
        return new JSONObject(jsonBuffer.toString());
    }

    public static String getRequestBody(HttpServletRequest request, ErrorService errorService) {
        var bodyBuffer = new StringBuilder();
        String line;
        try (BufferedReader reader = request.getReader()) {
            while ((line = reader.readLine()) != null) {
                bodyBuffer.append(line);
            }
        } catch (IOException e) {
            errorService.logError(-1, "Error reading request body: " + e.getMessage());
        }
        return bodyBuffer.toString();
    }

    public static String findUserIdWithEmail(String email, String token) {
        var response = ApiServiceHolder.apiService
                .sendGet("/admin/realms/dev/users?email=" + email, token)
                .block();

        JSONArray users = new JSONArray(response);

        if (users.length() == 0) {
            return null;
        }

        JSONObject user = users.getJSONObject(0);
        return user.getString("id");

    }

    public static String findUserIdWithUserName(String userName, String token) {
        var response = ApiServiceHolder.apiService
                .sendGet("/admin/realms/dev/users?username=" + userName, token)
                .block();

        JSONArray users = new JSONArray(response);

        if (users.length() == 0) {
            return null;
        }

        JSONObject user = users.getJSONObject(0);
        return user.getString("id");

    }

    public static int deleteUser(String userId, String token) {
        return ApiServiceHolder.apiService
                .sendDelete("/admin/realms/dev/users/" + userId, token)
                .block();
    }

    public static int deleteKeycloakUserByEmail(String email) {
        var token = getAuthToken();
        var userId = findUserIdWithEmail(email, token);
        if (userId != null) {
            return deleteUser(userId, token);
        } else {
            return 404; // Not Found
        }
    }

    public static int markKeycloakEmailVerified(String email) {
        var token = getAuthToken();
        var userId = findUserIdWithEmail(email, token);
        if (userId == null) {
            return 404;
        }

        var body = """
                {
                  "emailVerified": true,
                  "enabled": true
                }
                """;
        return ApiServiceHolder.apiService
                .sendPut(body, "/admin/realms/dev/users/" + userId, token)
                .block();
    }


    public static String getAuthToken() {
        var user = AdminCredentials.USER;
        var password = AdminCredentials.PASSWORD;
        MultiValueMap<String, String> formData = new LinkedMultiValueMap<>();
        formData.add("client_id", "admin-cli");
        formData.add("grant_type", "password");
        formData.add("username", user);
        formData.add("password", password);

        Map<String, Object> responseMap = ApiServiceHolder.apiService
                .sendPostRequest(formData, "/realms/master/protocol/openid-connect/token")
                .block();
        if (responseMap != null) {
            return  (String) responseMap.get("access_token");
        } else {
            return null;
        }
    }

    public static void syncNewPassword(String email, String newPassword) {
        var token = getAuthToken();
        var id = findUserIdWithEmail(email, token);
        if (id != null) {
            var body = """
                    {
                      "type": "password",
                      "value": "%s",
                      "temporary": false
                    }
                    """;
            var bodyValue = String.format(body, newPassword);
            ApiServiceHolder.apiService.sendPut(bodyValue,
                    "/admin/realms/dev/users/" + id + "/reset-password", token).block();
        }
    }

    public static int syncUser(final String userName,
                               final String firstName,
                                 final String lastName,
                               final String email,
                               final String password,
                               final String token) {
        var body = """
                {
                  "username": "%s",
                  "enabled": true,
                  "emailVerified": false,
                  "firstName": "%s",
                  "lastName": "%s",
                  "email": "%s",
                  "credentials": [
                    {
                      "type": "password",
                      "value": "%s",
                      "temporary": false
                    }
                  ]
                }
                
                """;
        var bodyValue = String.format(body, userName, firstName, lastName, email, password);

        return ApiServiceHolder.apiService.sendPostAndGetStatus(bodyValue,
                "/admin/realms/dev/users", token).block();
    }

    public static String getUserById(String userId, String token) {
        return ApiServiceHolder.apiService
                .sendGet("/admin/realms/dev/users/" + userId, token)
                .block();
    }

    public static int sendVerifyEmail(String userId, String token) {
        return ApiServiceHolder.apiService
                .sendPutWithoutBody(
                        "/admin/realms/dev/users/" + userId + "/send-verify-email",
                        token
                )
                .block();
    }

    public static boolean processLoginUnlockIfNeeded(HttpServletRequest request, UserService userService) {
        try {
            final var email = getEmailFromRequest(request).optString("email", null);
            final var verified = getEmailFromRequest(request).optBoolean("verified", false);
            if (verified) {
                userService.unlockUser(email);
                return true;
            }
        } catch (Exception e) {
            return false;
        }
        return false;
    }

    public static JSONObject getEmailFromRequest(HttpServletRequest request) throws IOException {
        Authentication auth = (Authentication) request.getUserPrincipal();
        var email = "";
        var verified = false;
        var result = new JSONObject("{'message': 'error'}");
        if (auth instanceof OAuth2AuthenticationToken oauth
                && oauth.getPrincipal() instanceof OidcUser user) {

            email = user.getEmail();
            verified = user.getEmailVerified();
            result = new JSONObject();
            result.put("email", email);
            result.put("verified", verified);
            System.out.println("Email: " + email);
            System.out.println("Verified: " + verified);
        }
        return result;
    }
}
