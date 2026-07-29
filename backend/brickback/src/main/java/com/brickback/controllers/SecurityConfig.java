package com.brickback.controllers;

import com.brickback.controllers.UserService;
import com.brickback.controllers.controller.EmitCoinsController;
import jakarta.servlet.DispatcherType;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.savedrequest.HttpSessionRequestCache;
import org.springframework.security.web.savedrequest.SavedRequest;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final UserService userService;

    public SecurityConfig(UserService userService) {
        this.userService = userService;
    }
//
//    @Bean
//    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
//        http
//                .authorizeHttpRequests(auth -> auth
//                        .anyRequest().authenticated()
//                )
//                .oauth2Login(oauth -> oauth
//                        .failureHandler((request, response, exception) -> {
//                            exception.printStackTrace();
//                            response.sendRedirect("/login?error");
//                        })
//                );
//
//        return http.build();
//    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        return http
                .authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(DispatcherType.FORWARD).permitAll()
                        .requestMatchers("/test").permitAll()
                        .requestMatchers("/test-admin/**").permitAll()
                        .requestMatchers("/register").permitAll()
                        .requestMatchers("/register-form").permitAll()
                        .requestMatchers("/registration-success").permitAll()
                        .requestMatchers("/forgot-password").permitAll()
                        .requestMatchers("/reset-password").permitAll()
                        .requestMatchers("/auth/**").permitAll()
                        .requestMatchers("/emit-coins/cancel").permitAll()
                        .requestMatchers("/emit-coins", "/emit-coins/**").authenticated()
                        .requestMatchers("/finance/me", "/profile", "/profile/**").authenticated()
                        .requestMatchers("/walled", "/walled/**").authenticated()
                        .requestMatchers("/js/**", "/css/**").permitAll()

                        .anyRequest().denyAll()
                )
                .exceptionHandling(exception -> exception
                        .authenticationEntryPoint(new LoginUrlAuthenticationEntryPoint("/oauth2/authorization/keycloak"))
                )
                .oauth2Login(oauth -> oauth
                        .loginPage("/oauth2/authorization/keycloak")
                        .successHandler((request, response, authentication) -> {
                            Object adminLogin = request.getSession().getAttribute(EmitCoinsController.ADMIN_LOGIN_SESSION_KEY);
                            if (Boolean.TRUE.equals(adminLogin)) {
                                request.getSession().removeAttribute(EmitCoinsController.ADMIN_LOGIN_SESSION_KEY);
                                response.sendRedirect("/emit-coins");
                                return;
                            }

                            String returnTo = (String) request.getSession().getAttribute(AuthFlowController.RETURN_TO_SESSION_KEY);
                            if (authentication.getPrincipal() instanceof OidcUser oidcUser
                                    && !Boolean.TRUE.equals(oidcUser.getEmailVerified())) {
                                String blockedReturnTo = returnTo == null ? "" : returnTo;
                                request.getSession().removeAttribute(AuthFlowController.RETURN_TO_SESSION_KEY);
                                request.getSession().invalidate();
                                response.sendRedirect("/auth/email-verification-required?returnTo="
                                        + URLEncoder.encode(blockedReturnTo, StandardCharsets.UTF_8));
                                return;
                            }

                            if (returnTo != null && !returnTo.isBlank()) {
                                response.sendRedirect("/auth/complete");
                                return;
                            }

                            SavedRequest savedRequest = new HttpSessionRequestCache().getRequest(request, response);
                            if (savedRequest != null) {
                                response.sendRedirect(savedRequest.getRedirectUrl());
                                return;
                            }

                            response.sendRedirect("/profile");
                        })
                        .failureHandler((request, response, exception) -> {
                            System.out.println("=== OAUTH LOGIN FAILURE ===");
                            System.out.println("Exception class: " + exception.getClass().getName());
                            System.out.println("Message: " + exception.getMessage());
                            exception.printStackTrace();
                            response.sendRedirect("/oauth2/authorization/keycloak");
                        })
                        .userInfoEndpoint(userInfo -> userInfo
                                .oidcUserService(this.oidcUserService())
                        )
                )
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .csrf(AbstractHttpConfigurer::disable)
                .build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(List.of(
                "http://localhost:5173",
                "http://127.0.0.1:5173",
                "http://localhost:5174",
                "http://127.0.0.1:5174",
                "http://localhost:5175",
                "http://127.0.0.1:5175",
                "http://localhost:18080",
                "http://127.0.0.1:18080"
        ));
        configuration.setAllowedMethods(List.of("GET", "POST", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    private OAuth2UserService<OidcUserRequest, OidcUser> oidcUserService() {
        OidcUserService delegate = new OidcUserService();

        return (OidcUserRequest userRequest) -> {
            OidcUser oidcUser = delegate.loadUser(userRequest);
         //   userService.syncUserFromOidc(oidcUser);
            return oidcUser;
        };
    }

    @Bean
    public ApplicationRunner debugSecurityFilters(org.springframework.security.web.FilterChainProxy proxy) {
        return args -> {
            System.out.println(">>> Registered Spring Security Filters:");
            proxy.getFilterChains().forEach(chain -> {
                System.out.println("  - Filters: " + chain.getFilters());
            });
        };
    }
}
