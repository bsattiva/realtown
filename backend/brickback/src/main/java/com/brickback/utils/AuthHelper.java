package com.brickback.utils;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class AuthHelper {

    private static JdbcTemplate jdbcTemplate;

    @Autowired
    public AuthHelper(JdbcTemplate jdbcTemplate) {
        AuthHelper.jdbcTemplate = jdbcTemplate;
    }

    private static boolean auth(int requiredLevel, int userId) {
        if (requiredLevel == 0) {
            return true;
        }

        Boolean authorized = jdbcTemplate.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM profile WHERE id = ? AND level >= ?)",
                Boolean.class,
                userId,
                requiredLevel
        );

        return Boolean.TRUE.equals(authorized);
    }

    public static int getResourceLevel(String resourceName) {
        Integer level = jdbcTemplate.queryForObject(
                "SELECT COALESCE((SELECT level FROM resource_profile WHERE resource = ?), 0)",
                Integer.class,
                resourceName
        );

        return level == null ? 0 : level;
    }

    public static int getUserLevel(int userId) {
        Integer level = jdbcTemplate.queryForObject(
                "SELECT COALESCE((SELECT level FROM profile WHERE id = ?), 0)",
                Integer.class,
                userId
        );

        return level == null ? 0 : level;
    }

    public static boolean auth(String resourceName, int userId) {
        return auth(getResourceLevel(resourceName), userId);
    }
}
