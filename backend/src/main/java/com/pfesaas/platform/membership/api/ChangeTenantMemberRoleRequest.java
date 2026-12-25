package com.pfesaas.platform.membership.api;

import com.pfesaas.platform.membership.MembershipRole;
import jakarta.validation.constraints.NotNull;

public record ChangeTenantMemberRoleRequest(@NotNull MembershipRole role) {
}
