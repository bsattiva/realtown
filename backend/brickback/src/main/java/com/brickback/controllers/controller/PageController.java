package com.brickback.controllers.controller;

import com.brickback.controllers.controller.validation.RegisterRequest;
import com.brickback.controllers.AuthFlowController;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.net.URI;
import java.net.URISyntaxException;

@Controller
public class PageController {

    @GetMapping("/register-form")
    public String showRegisterForm(@RequestParam(value = "returnTo", required = false) String returnTo, Model model) {
        model.addAttribute("registerRequest", new RegisterRequest());
        model.addAttribute("returnTo", returnTo);
        return "register";
    }

    @GetMapping("/registration-success")
    public String showRegistrationSuccessPage(@RequestParam(value = "returnTo", required = false) String returnTo, Model model) {
        model.addAttribute("returnTo", returnTo);
        model.addAttribute("returnToOrigin", returnToOrigin(returnTo));
        model.addAttribute("welcomePackageUnits", 100);
        return "registration-success";
    }

    @GetMapping("/forgot-password")
    public String showForgotPasswordPage() {
        return "forgot-password";
    }

    @GetMapping("/reset-password")
    public String showResetPasswordPage(@RequestParam("token") String token, Model model) {
        model.addAttribute("token", token);
        return "reset-password";
    }

    private static String returnToOrigin(String returnTo) {
        if (!AuthFlowController.isAllowedReturnTo(returnTo)) {
            return null;
        }

        try {
            URI uri = new URI(returnTo);
            int port = uri.getPort();
            return uri.getScheme() + "://" + uri.getHost() + (port >= 0 ? ":" + port : "");
        } catch (URISyntaxException ex) {
            return null;
        }
    }
}
