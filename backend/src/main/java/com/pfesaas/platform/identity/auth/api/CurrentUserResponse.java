package com.pfesaas.platform.identity.auth.api;

import com.pfesaas.platform.identity.UserStatus;
import com.pfesaas.platform.membership.persistence.UserMembershipSummary;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record CurrentUserResponse(
        UUID id,
        String email,
        String displayName,
        UserStatus status,
        Instant createdAt,
        List<String> platformRoles,
        List<UserMembershipSummary> memberships) {
}
