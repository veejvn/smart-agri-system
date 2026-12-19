package com.agriculture.common.core;

import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Immutable representation of an authenticated caller verified by API Gateway.
 */
public record AuthenticatedUser(Long id, String username, Set<String> roles) {

    public AuthenticatedUser {
        roles = roles == null
                ? Set.of()
                : roles.stream()
                        .filter(role -> role != null && !role.isBlank())
                        .map(AuthenticatedUser::normalizeRole)
                        .collect(Collectors.toUnmodifiableSet());
    }

    public boolean hasRole(String role) {
        if (role == null || role.isBlank()) {
            return false;
        }
        return roles.contains(normalizeRole(role));
    }

    public boolean isAdmin() {
        return hasRole("ROLE_ADMIN");
    }

    public static String normalizeRole(String role) {
        String trimmed = role.trim().toUpperCase(Locale.ROOT);
        return trimmed.startsWith("ROLE_") ? trimmed : "ROLE_" + trimmed;
    }
}
