package com.brickback.utils;

import com.brickback.controllers.ErrorService;
import org.springframework.beans.factory.annotation.Autowired;

public class Helper {


    public static String generateRandomString(int length) {
        final var chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";
        var sb = new StringBuilder();
        for (int i = 0; i < length; i++) {
            int index = (int) (Math.random() * chars.length());
            sb.append(chars.charAt(index));
        }
        return sb.toString();
    }

}
