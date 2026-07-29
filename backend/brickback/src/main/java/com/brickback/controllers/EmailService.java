package com.brickback.controllers;

import org.springframework.stereotype.Service;


public interface EmailService {
    void sendPasswordResetEmail(String to, String resetToken);
}