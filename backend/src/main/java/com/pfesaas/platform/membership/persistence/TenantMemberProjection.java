package com.pfesaas.platform.membership.persistence;

import com.pfesaas.platform.membership.MembershipRole;
import com.pfesaas.platform.membership.MembershipStatus;
import java.time.Instant;
import java.util.UUID;

public record TenantMemberProjection(
        UUID membershipId,
        UUID userId,
        String email,
        String displayName,
        MembershipRole role,
        MembershipStatus status,
        Instant createdAt,
        Instant updatedAt) {
}
