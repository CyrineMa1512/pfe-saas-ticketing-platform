package com.pfesaas.platform.identity;

import java.time.Instant;
import java.util.UUID;

public record UserProfile(
        UUID id,
        String email,
        String displayName,
        UserStatus status,
        long authVersion,
        Instant createdAt,
        Instant updatedAt) {

    public static UserProfile from(User user) {
        return new UserProfile(
                user.id(),
                user.email(),
                user.displayName(),
                user.status(),
                user.authVersion(),
                user.createdAt(),
                user.updatedAt());
    }
}
