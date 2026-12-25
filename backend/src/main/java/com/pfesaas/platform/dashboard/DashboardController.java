package com.pfesaas.platform.dashboard;

import com.pfesaas.platform.identity.auth.security.AuthenticatedUserPrincipal;
import com.pfesaas.platform.membership.MembershipRole;
import com.pfesaas.platform.shared.exception.AccessDeniedDomainException;
import com.pfesaas.platform.tenant.security.TenantAuthorizationService;
import com.pfesaas.platform.tenant.security.TenantContext;
import com.pfesaas.platform.tenant.security.TenantContextHolder;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class DashboardController {

    private final DashboardService dashboardService;
    private final TenantAuthorizationService authorizationService;

    public DashboardController(
            DashboardService dashboardService, TenantAuthorizationService authorizationService) {
        this.dashboardService = dashboardService;
        this.authorizationService = authorizationService;
    }

    @GetMapping("/api/v1/platform/dashboard")
    public PlatformDashboardResponse platformDashboard(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal) {
        if (principal == null) {
            throw new AccessDeniedDomainException();
        }
        authorizationService.requirePlatformSuperAdmin();
        return dashboardService.platform();
    }

    @GetMapping("/api/v1/tenants/{tenantId}/dashboard")
    public Object tenantDashboard(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal, @PathVariable UUID tenantId) {
        TenantContext context = TenantContextHolder.requireContext();
        if (principal == null
                || !context.userId().equals(principal.userId())
                || !context.tenantId().equals(tenantId)) {
            throw new AccessDeniedDomainException();
        }
        return switch (context.membershipRole()) {
            case TENANT_ADMIN -> {
                authorizationService.requireActiveTenantAdmin();
                yield dashboardService.tenantAdmin();
            }
            case AGENT_SUPPORT -> {
                authorizationService.requireActiveAgentSupport();
                yield dashboardService.agent();
            }
            case USER -> {
                authorizationService.requireActiveTenantUser();
                yield dashboardService.user();
            }
        };
    }
}
