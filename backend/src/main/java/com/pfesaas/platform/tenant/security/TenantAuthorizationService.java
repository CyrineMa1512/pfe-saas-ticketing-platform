package com.pfesaas.platform.tenant.security;

import com.pfesaas.platform.identity.IdentityService;
import com.pfesaas.platform.identity.PlatformRole;
import com.pfesaas.platform.identity.auth.security.AuthenticatedUserPrincipal;
import com.pfesaas.platform.membership.MembershipRole;
import com.pfesaas.platform.shared.exception.AccessDeniedDomainException;
import com.pfesaas.platform.tenant.TenantService;
import com.pfesaas.platform.tenant.TenantStatus;
import java.util.Objects;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

@Service
public class TenantAuthorizationService {

    private final IdentityService identityService;
    private final TenantService tenantService;

    public TenantAuthorizationService(IdentityService identityService, TenantService tenantService) {
        this.identityService = identityService;
        this.tenantService = tenantService;
    }

    public boolean hasActiveTenantAdmin() {
        return hasTenantRole(MembershipRole.TENANT_ADMIN);
    }

    public boolean hasActiveMembership() {
        return TenantContextHolder.getContext() != null;
    }

    public void requireActiveMembership() {
        TenantContextHolder.requireContext();
    }

    public boolean hasActiveAgentSupport() {
        return hasTenantRole(MembershipRole.AGENT_SUPPORT);
    }

    public boolean hasActiveTenantUser() {
        return hasTenantRole(MembershipRole.USER);
    }

    public void requireActiveTenantAdmin() {
        requireTenantRole(MembershipRole.TENANT_ADMIN);
    }

    public void requireActiveAgentSupport() {
        requireTenantRole(MembershipRole.AGENT_SUPPORT);
    }

    public void requireActiveTenantUser() {
        requireTenantRole(MembershipRole.USER);
    }

    public boolean hasPlatformSuperAdmin() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof AuthenticatedUserPrincipal principal)) {
            return false;
        }
        return identityService.hasPlatformRole(principal.userId(), PlatformRole.SUPER_ADMIN);
    }

    public void requirePlatformSuperAdmin() {
        if (!hasPlatformSuperAdmin()) {
            throw new AccessDeniedDomainException();
        }
    }

    public void requireTenantWritable() {
        TenantContext context = TenantContextHolder.requireContext();
        if (context.tenantStatus() != TenantStatus.ACTIVE || !tenantService.isActive(context.tenantId())) {
            throw new AccessDeniedDomainException();
        }
    }

    private boolean hasTenantRole(MembershipRole requiredRole) {
        TenantContext context = TenantContextHolder.getContext();
        return context != null && context.membershipRole() == requiredRole;
    }

    private void requireTenantRole(MembershipRole requiredRole) {
        Objects.requireNonNull(requiredRole, "requiredRole is required");
        if (!hasTenantRole(requiredRole)) {
            throw new AccessDeniedDomainException();
        }
    }
}
