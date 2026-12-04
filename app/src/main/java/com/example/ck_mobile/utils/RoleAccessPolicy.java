package com.example.ck_mobile.utils;

import java.util.Locale;

/**
 * Pure role comparison policy shared by protected Activities and local unit tests.
 * A missing or blank role is always denied.
 */
public final class RoleAccessPolicy {
    private RoleAccessPolicy() {
    }

    public static String normalize(String role) {
        if (role == null) {
            return "";
        }
        return role.trim().toUpperCase(Locale.ROOT);
    }

    public static boolean allows(String actualRole, String requiredRole) {
        String actual = normalize(actualRole);
        String required = normalize(requiredRole);
        return !actual.isEmpty() && !required.isEmpty() && actual.equals(required);
    }
}
