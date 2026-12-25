package com.pfesaas.platform.membership.api;

import com.pfesaas.platform.membership.MembershipRole;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record AddTenantMemberRequest(@NotNull UUID userId, @NotNull MembershipRole role) {
}
