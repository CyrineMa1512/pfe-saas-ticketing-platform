package com.pfesaas.platform.membership.persistence;

import com.pfesaas.platform.membership.MembershipRole;
import com.pfesaas.platform.membership.MembershipStatus;
import java.util.UUID;

public record UserMembershipSummary(
        UUID tenantId,
        String tenantName,
        MembershipRole membershipRole,
        MembershipStatus membershipStatus) {
}
