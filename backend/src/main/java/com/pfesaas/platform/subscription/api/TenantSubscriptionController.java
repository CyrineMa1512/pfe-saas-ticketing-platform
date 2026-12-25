package com.pfesaas.platform.subscription.api;

import com.pfesaas.platform.identity.auth.security.AuthenticatedUserPrincipal;
import com.pfesaas.platform.shared.exception.AccessDeniedDomainException;
import com.pfesaas.platform.subscription.TenantSubscriptionManagementService;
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
@RequestMapping("/api/v1/tenants/{tenantId}/subscription")
public class TenantSubscriptionController {

    private final TenantSubscriptionManagementService subscriptionManagementService;
    private final TenantAuthorizationService tenantAuthorizationService;

    public TenantSubscriptionController(
            TenantSubscriptionManagementService subscriptionManagementService,
            TenantAuthorizationService tenantAuthorizationService) {
        this.subscriptionManagementService = subscriptionManagementService;
        this.tenantAuthorizationService = tenantAuthorizationService;
    }

    @GetMapping
    public TenantSubscriptionHistoryResponse history(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal, @PathVariable UUID tenantId) {
        TenantContext context = requireTenantAdminContext(principal, tenantId);
        tenantAuthorizationService.requireActiveTenantAdmin();
        return TenantSubscriptionHistoryResponse.from(
                subscriptionManagementService.historyForTenant(context.tenantId()));
    }

    private TenantContext requireTenantAdminContext(
            AuthenticatedUserPrincipal principal, UUID requestedTenantId) {
        TenantContext context = TenantContextHolder.requireContext();
        if (principal == null
                || !context.userId().equals(principal.userId())
                || !context.tenantId().equals(requestedTenantId)) {
            throw new AccessDeniedDomainException();
        }
        return context;
    }
}
