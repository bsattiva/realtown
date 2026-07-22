package com.realworld.financeback;

import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class FinanceMailService {
    private final JavaMailSender mailSender;

    @Value("${app.mail.from}")
    private String fromEmail;

    public FinanceMailService(JavaMailSender mailSender) {
        this.mailSender = mailSender;
    }

    public void sendEmissionRequested(String to, UUID requestId, long amount, OffsetDateTime executeAfter, String cancelUrl) {
        String subject = "Coin emission requested";
        String body = """
                A coin emission was requested.

                Request ID: %s
                Amount: %d coins
                Scheduled execution: %s

                To cancel this emission before it executes, use this link:
                %s

                If you did not request this, cancel it immediately.
                """.formatted(requestId, amount, executeAfter, cancelUrl);

        send(to, subject, body);
    }

    public void sendEmissionCancelled(String to, UUID requestId, long amount) {
        send(to, "Coin emission cancelled", """
                Coin emission request %s was cancelled.

                Amount: %d coins
                """.formatted(requestId, amount));
    }

    public void sendEmissionExecuted(String to, UUID requestId, long amount, long emittedCoins, long unlockedTiles) {
        send(to, "Coin emission executed", """
                Coin emission request %s has executed.

                Requested amount: %d coins
                Emitted coins: %d
                Newly unlocked tiles: %d
                """.formatted(requestId, amount, emittedCoins, unlockedTiles));
    }

    public void sendEmissionFailed(String to, UUID requestId, long amount, String reason) {
        send(to, "Coin emission failed", """
                Coin emission request %s failed.

                Requested amount: %d coins
                Reason: %s
                """.formatted(requestId, amount, reason));
    }

    private void send(String to, String subject, String body) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(fromEmail);
        message.setTo(to);
        message.setSubject(subject);
        message.setText(body);
        mailSender.send(message);
    }
}
