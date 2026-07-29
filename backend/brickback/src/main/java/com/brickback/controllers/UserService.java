package com.brickback.controllers;

import com.brickback.controllers.controller.validation.RegisterRequest;
import com.brickback.entity.PasswordReset;
import com.brickback.entity.User;
import com.brickback.repository.ResetPasswordRepository;
import com.brickback.repository.UserRepository;
import com.brickback.utils.EncryptionUtils;
import com.brickback.utils.Helper;
import com.brickback.utils.HttpHelper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.parameters.P;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.brickback.utils.HashUtils.sha256;

// Your own imports:

@Service
public class UserService {
    private final UserRepository userRepository;
    private final ResetPasswordRepository resetPasswordRepository;
    private final JdbcTemplate jdbcTemplate;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    @Autowired
    public UserService(UserRepository userRepository, ResetPasswordRepository resetPasswordRepository, JdbcTemplate jdbcTemplate) {
        this.userRepository = userRepository;
        this.resetPasswordRepository = resetPasswordRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    public boolean unlockUser(String email) {
        String hashedEmail = sha256(email.toLowerCase().trim());
        return userRepository.findFirstByHashedEmailOrderByIdDesc(hashedEmail).map(user -> {
            boolean wasLocked = user.isLocked();
            user.setLocked(false);
            userRepository.save(user);
            return wasLocked;
        }).orElse(false);
    }

    public void lockLatestUserForWelcomeTest(String email) {
        String hashedEmail = sha256(email.toLowerCase().trim());
        userRepository.findFirstByHashedEmailOrderByIdDesc(hashedEmail).ifPresent(user -> {
            user.setLocked(true);
            userRepository.save(user);
        });
    }

    public void resetPassword(String email, String newPassword) {
        final var hashedEmail = sha256(email.toLowerCase().trim());
        userRepository.findFirstByHashedEmailOrderByIdDesc(hashedEmail).ifPresent(user -> {
            String encryptedPassword = encoder.encode(newPassword);
            user.setEncryptedPassword(encryptedPassword);
            userRepository.save(user);
        });
    }

    public int resetPasswordByToken(String token, String newPassword) {
        final var reset = resetPasswordRepository.findByToken(token)
                .filter(r -> r.getDate().isAfter(LocalDateTime.now().minusDays(1)))
                .orElseThrow(() -> new IllegalArgumentException("Invalid or expired token"));
        resetPasswordRepository.delete(reset);
        resetPasswordById(reset.getUserId(), newPassword);
        return reset.getUserId();
    }

    public void resetPasswordById(int id, String newPassword) {
        userRepository.findById((long) id).ifPresent(user -> {
            String encryptedPassword = encoder.encode(newPassword);
            user.setEncryptedPassword(encryptedPassword);
            userRepository.save(user);
        });
    }

    public String resetPasswordFlow(String email) {
        final var token = Helper.generateRandomString(32);

        return "";
    }



    public UUID saveUser(RegisterRequest request) {
        String encryptedUserName = EncryptionUtils.encrypt(request.getUserName());
        String encryptedEmail = EncryptionUtils.encrypt(request.getEmail());
        var email = request.getEmail();
        String normalized = email.toLowerCase().trim();
        String hashed_email = sha256(normalized);
        var password = request.getPassword();
        String encryptedPassword = encoder.encode(request.getPassword());

        User user = new User();
        user.setEncryptedUsername(encryptedUserName);
        user.setEncryptedPassword(encryptedPassword);
        user.setEncryptedEmail(encryptedEmail);
        user.setHashedEmail(hashed_email);
        UUID userUuid = UUID.randomUUID();
        user.setUserId(userUuid);
        user.setLocked(true);
        user.setCreated(LocalDateTime.now());


        userRepository.save(user);
        return userUuid;
    }

    public int findUserIdByEmail(String email) {
        final var hashedEmail = sha256(email.toLowerCase().trim());
        return userRepository.findFirstByHashedEmailOrderByIdDesc(hashedEmail).map(user -> Math.toIntExact(user.getId()))
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
    }

    public UUID findUserUuidByEmail(String email) {
        final var hashedEmail = sha256(email.toLowerCase().trim());
        return userRepository.findFirstByHashedEmailOrderByIdDesc(hashedEmail)
                .map(User::getUserId)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
    }

    public String findEmailById(int userId) {
        return userRepository.findById((long) userId).map(user -> EncryptionUtils.decrypt(user.getEncryptedEmail()))
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
    }

    public String getResetTokenByEmail(String email) {
        final var hashedEmail = sha256(email.toLowerCase().trim());
        final var userId = userRepository.findFirstByHashedEmailOrderByIdDesc(hashedEmail).map(user -> String.valueOf(user.getId()))
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        final var token = resetPasswordRepository.findFirstByUserIdOrderByDateDesc(Integer.parseInt(userId)).stream()
                .filter(reset -> reset.getDate().isAfter(LocalDateTime.now().minusDays(1)))
                .findFirst()
                .map(PasswordReset::getToken)
                .orElseThrow(() -> new IllegalArgumentException("No valid reset token found"));
        return token;
    }

    public void deleteUserByEmail(final String email) {
        String hashedEmail = sha256(email.toLowerCase().trim());
        HttpHelper.deleteKeycloakUserByEmail(email);

        List<User> users = userRepository.findAllByHashedEmail(hashedEmail);
        boolean profileTableExists = Boolean.TRUE.equals(jdbcTemplate.queryForObject(
                "select to_regclass('public.profile') is not null",
                Boolean.class
        ));
        for (User user : users) {
            if (profileTableExists) {
                jdbcTemplate.update("delete from profile where id = ?", user.getId());
            }
            resetPasswordRepository.deleteByUserId(Math.toIntExact(user.getId()));
        }
        userRepository.deleteAll(users);
    }



}
