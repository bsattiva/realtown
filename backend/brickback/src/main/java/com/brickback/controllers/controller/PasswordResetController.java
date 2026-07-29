package com.brickback.controllers.controller;


import com.brickback.controllers.*;
import com.brickback.repository.UserRepository;
import com.brickback.utils.HttpHelper;
import jakarta.servlet.http.HttpServletRequest;
import org.json.JSONObject;
import org.springframework.http.ResponseEntity;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/auth")
public class PasswordResetController {

    private final EmailService emailService;
    private final ErrorService errorService;
    private final PasswordResetService passwordResetService;
    private final ResetLockedService resetLockedService;
    private final UserService userService;

    @Autowired
    public PasswordResetController(EmailService emailService,
                                   ErrorService errorService,
                                   PasswordResetService passwordResetService,
                                   ResetLockedService resetLockedService,
                                      UserService userService) {
        this.errorService = errorService;
        this.emailService = emailService;
        this.passwordResetService = passwordResetService;
        this.resetLockedService = resetLockedService;
        this.userService = userService;
    }



    @PostMapping("/forgot-password")
    public String forgotPassword(HttpServletRequest request) {
        final String address = request.getHeader("address");
        final var email = new JSONObject(HttpHelper.getRequestBody(request, errorService)).getString("email");
        final var userId = userService.findUserIdByEmail(email);
        passwordResetService.resetPasswordFlow(userId, address, email, emailService);

        return "Password reset email sent";
    }

    @PostMapping("/reset")
    public ResponseEntity<String> resetPassword(HttpServletRequest request) {
        final var body = new JSONObject(HttpHelper.getRequestBody(request, errorService));
        final var token = body.getString("token");
        final var newPassword = body.getString("password");
        try {
            final var id = userService.resetPasswordByToken(token, newPassword);
            var email = userService.findEmailById(id);
            HttpHelper.syncNewPassword(email, newPassword);
            return ResponseEntity.ok("Password has been reset");
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body("Invalid or expired reset link");
        } catch (Exception e) {
            errorService.logError(-1, "Password reset failed: " + e.getMessage());
            return ResponseEntity.internalServerError().body("Password reset failed");
        }

    }
}
