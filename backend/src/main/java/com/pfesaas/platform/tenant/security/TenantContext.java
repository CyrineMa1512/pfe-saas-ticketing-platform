package com.pfesaas.platform.tenant.security;

import com.pfesaas.platform.membership.MembershipRole;
import com.pfesaas.platform.tenant.TenantStatus;
import java.util.Objects;
import java.util.UUID;

public record TenantContext(
        UUID tenantId, UUID userId, MembershipRole membershipRole, TenantStatus tenantStatus) {

    public TenantContext {
        Objects.requireNonNull(tenantId, "tenantId is required");
        Objects.requireNonNull(userId, "userId is required");
        Objects.requireNonNull(membershipRole, "membershipRole is required");
        Objects.requireNonNull(tenantStatus, "tenantStatus is required");
    }
}
