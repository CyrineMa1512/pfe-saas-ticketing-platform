package com.pfesaas.platform.identity;

import java.util.Locale;

public final class EmailNormalizer {

    private EmailNormalizer() {
    }

    public static String normalize(String email) {
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("email is required");
        }
        String normalized = email.strip().toLowerCase(Locale.ROOT);
        if (normalized.length() > 254) {
            throw new IllegalArgumentException("email cannot exceed 254 characters");
        }
        if (normalized.indexOf('@') <= 0 || normalized.indexOf('@') != normalized.lastIndexOf('@')) {
            throw new IllegalArgumentException("email must contain exactly one @");
        }
        return normalized;
    }
}
