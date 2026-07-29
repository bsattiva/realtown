package com.brickback.utils;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class AdminCredentials {

    public static String USER;
    public static String PASSWORD;

    @Value("${admin.user}")
    public void setUser(String user) {
        USER = user;
    }

    @Value("${admin.password}")
    public void setPassword(String password) {
        PASSWORD = password;
    }
}