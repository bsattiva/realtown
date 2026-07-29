package com.brickback.utils;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
public class PropertyUtil {

    private static Environment environment;

    @Autowired
    public PropertyUtil(Environment env) {
        PropertyUtil.environment = env;
    }

    public static String getProperty(String key) {
        return environment.getProperty(key);
    }
}
