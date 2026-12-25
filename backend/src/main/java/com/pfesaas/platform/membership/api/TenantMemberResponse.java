package com.pfesaas.platform.membership.api;

import com.pfesaas.platform.identity.UserProfile;
import com.pfesaas.platform.membership.Membership;
import com.pfesaas.platform.membership.MembershipRole;
import com.pfesaas.platform.membership.MembershipStatus;
import com.pfesaas.platform.membership.persistence.TenantMemberProjection;
import java.time.Instant;
import java.util.UUID;

public record TenantMemberResponse(
        UUID membershipId,
        UUID userId,
        String email,
        String displayName,
        MembershipRole role,
        MembershipStatus status,
        Instant createdAt,
        Instant updatedAt) {

    public static TenantMemberResponse from(TenantMemberProjection member) {
        return new TenantMemberResponse(
                member.membershipId(),
                member.userId(),
                member.email(),
                member.displayName(),
                member.role(),
                member.status(),
                member.createdAt(),
                member.updatedAt());
    }

    public static TenantMemberResponse from(Membership membership, UserProfile user) {
        return new TenantMemberResponse(
                membership.id(),
                membership.userId(),
                user.email(),
                user.displayName(),
                membership.role(),
                membership.status(),
                membership.createdAt(),
                membership.updatedAt());
    }
}
