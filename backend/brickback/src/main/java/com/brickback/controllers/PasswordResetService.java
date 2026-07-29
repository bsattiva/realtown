package com.brickback.controllers;

import com.brickback.entity.PasswordReset;
import com.brickback.repository.ResetLockedRepository;
import com.brickback.repository.ResetPasswordRepository;
import com.brickback.utils.Helper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import java.time.LocalDateTime;

@Service
public class PasswordResetService {
    private static final int MAX_REQUESTS_PER_IP_PER_DAY = 15;
    private final ResetPasswordRepository resetPasswordRepository;
    private final UserService userService;
    private final ResetLockedRepository resetLockedRepository;

    @Autowired
    public PasswordResetService(ResetPasswordRepository resetPasswordRepository, UserService userService,
                                ResetLockedRepository resetLockedRepository) {
        this.resetPasswordRepository = resetPasswordRepository;
        this.userService = userService;
        this.resetLockedRepository = resetLockedRepository;
    }

    public void deleteExpiredTokens() {
        LocalDateTime cutoff = LocalDateTime.now().minusDays(1);
        resetPasswordRepository.deleteAllExpired(cutoff);
    }

    public void resetPasswordFlow(final int userId,
                                  final String ip,
                                  final String emailAddress,
                                  EmailService emailService) {
        if (notTooManyRequestsFromIp(ip, resetLockedRepository)) {
            resetPasswordRepository.deleteByUserId(userId);

            final var token = Helper.generateRandomString(32);
            var reset = new PasswordReset();
            reset.setUserId(userId);
            reset.setToken(token);
            reset.setDate(LocalDateTime.now());
            reset.setAddress(ip);

            resetPasswordRepository.saveAndFlush(reset);
            emailService.sendPasswordResetEmail(emailAddress, token);
            deleteExpiredTokens();
        } else {
            resetLockedRepository.findByAddress(ip).ifPresentOrElse(
                locked -> {
                    locked.setLocked(true);
                    resetLockedRepository.save(locked);
                },
                () -> {
                    var locked = new com.brickback.entity.ResetLocked();
                    locked.setAddress(ip);
                    locked.setLocked(true);
                    resetLockedRepository.save(locked);
                }
            );
        }
    }

    public int getUserIdByToken(String token) {
        return resetPasswordRepository.findByToken(token)
                .map(PasswordReset::getUserId)
                .orElseThrow(() -> new IllegalArgumentException("Invalid token"));
    }

    private boolean notTooManyRequestsFromIp(final String ip, ResetLockedRepository resetLockedRepository) {
        final var rows = resetPasswordRepository.findByAddress(ip);
        if (rows.size() < MAX_REQUESTS_PER_IP_PER_DAY) {
            resetLockedRepository.findByAddress(ip).ifPresent(locked -> {
                if (locked.isLocked()) {
                    locked.setLocked(false);
                    resetLockedRepository.save(locked);
                }
            });
            return true;
        }
        return false;
    }


}
