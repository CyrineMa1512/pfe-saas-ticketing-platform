package com.pfesaas.platform.audit.api;

import com.pfesaas.platform.audit.AuditEventService;
import com.pfesaas.platform.identity.auth.security.AuthenticatedUserPrincipal;
import com.pfesaas.platform.shared.exception.AccessDeniedDomainException;
import com.pfesaas.platform.tenant.security.TenantAuthorizationService;
import com.pfesaas.platform.tenant.security.TenantContext;
import com.pfesaas.platform.tenant.security.TenantContextHolder;
import com.pfesaas.platform.membership.MembershipRole;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/audit-logs")
public class TenantAuditController {

    private static final int MAX_PAGE_SIZE = 100;

    private final AuditEventService auditEventService;
    private final TenantAuthorizationService authorizationService;

    public TenantAuditController(
            AuditEventService auditEventService, TenantAuthorizationService authorizationService) {
        this.auditEventService = auditEventService;
        this.authorizationService = authorizationService;
    }

    @GetMapping
    public AuditEventPageResponse list(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID tenantId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        TenantContext context = TenantContextHolder.requireContext();
        if (principal == null
                || !context.userId().equals(principal.userId())
                || !context.tenantId().equals(tenantId)) {
            throw new AccessDeniedDomainException();
        }
        MembershipRole role = context.membershipRole();
        boolean ticketOnly;
        if (role == MembershipRole.TENANT_ADMIN) {
            authorizationService.requireActiveTenantAdmin();
            ticketOnly = false;
        } else if (role == MembershipRole.AGENT_SUPPORT) {
            authorizationService.requireActiveAgentSupport();
            ticketOnly = true;
        } else {
            throw new AccessDeniedDomainException();
        }
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("Invalid pagination values");
        }
        return AuditEventPageResponse.from(auditEventService.tenantHistory(
                context.tenantId(),
                ticketOnly,
                PageRequest.of(
                        page,
                        size,
                        Sort.by(Sort.Direction.DESC, "occurredAt").and(Sort.by(Sort.Direction.DESC, "id")))));
    }
}
