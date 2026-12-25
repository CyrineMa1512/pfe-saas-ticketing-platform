package com.pfesaas.platform.identity.auth.api;

import com.pfesaas.platform.identity.UserProfile;
import com.pfesaas.platform.identity.UserStatus;
import java.time.Instant;
import java.util.UUID;

public record AccountResponse(
        UUID id, String email, String displayName, UserStatus status, Instant createdAt) {

    public static AccountResponse from(UserProfile profile) {
        return new AccountResponse(
                profile.id(),
                profile.email(),
                profile.displayName(),
                profile.status(),
                profile.createdAt());
    }
}
