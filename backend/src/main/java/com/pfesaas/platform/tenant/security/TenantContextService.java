package com.pfesaas.platform.tenant.security;

import com.pfesaas.platform.identity.IdentityService;
import com.pfesaas.platform.identity.PlatformRole;
import com.pfesaas.platform.membership.Membership;
import com.pfesaas.platform.membership.MembershipService;
import com.pfesaas.platform.membership.MembershipStatus;
import com.pfesaas.platform.shared.exception.AccessDeniedDomainException;
import com.pfesaas.platform.tenant.Tenant;
import com.pfesaas.platform.tenant.TenantService;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TenantContextService {

    private final IdentityService identityService;
    private final MembershipService membershipService;
    private final TenantService tenantService;

    public TenantContextService(
            IdentityService identityService,
            MembershipService membershipService,
            TenantService tenantService) {
        this.identityService = identityService;
        this.membershipService = membershipService;
        this.tenantService = tenantService;
    }

    @Transactional(readOnly = true)
    public TenantContext establish(UUID authenticatedUserId, UUID selectedTenantId) {
        Objects.requireNonNull(authenticatedUserId, "authenticatedUserId is required");
        Objects.requireNonNull(selectedTenantId, "selectedTenantId is required");

        if (!identityService.isActiveUser(authenticatedUserId)
                || identityService.hasPlatformRole(authenticatedUserId, PlatformRole.SUPER_ADMIN)) {
            throw new AccessDeniedDomainException();
        }

        Membership membership = membershipService.findMembership(authenticatedUserId, selectedTenantId)
                .filter(value -> value.status() == MembershipStatus.ACTIVE)
                .orElseThrow(AccessDeniedDomainException::new);
        Tenant tenant = tenantService.getTenant(selectedTenantId);

        return new TenantContext(tenant.id(), authenticatedUserId, membership.role(), tenant.status());
    }
}
