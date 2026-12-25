package com.pfesaas.platform.audit.api;

import com.pfesaas.platform.audit.AuditEventService;
import com.pfesaas.platform.identity.auth.security.AuthenticatedUserPrincipal;
import com.pfesaas.platform.tenant.security.TenantAuthorizationService;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/platform/audit-logs")
public class PlatformAuditController {

    private static final int MAX_PAGE_SIZE = 100;

    private final AuditEventService auditEventService;
    private final TenantAuthorizationService authorizationService;

    public PlatformAuditController(
            AuditEventService auditEventService, TenantAuthorizationService authorizationService) {
        this.auditEventService = auditEventService;
        this.authorizationService = authorizationService;
    }

    @GetMapping
    public AuditEventPageResponse list(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        authorizationService.requirePlatformSuperAdmin();
        if (principal == null || page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("Invalid audit request");
        }
        return AuditEventPageResponse.from(auditEventService.platformHistory(
                PageRequest.of(
                        page,
                        size,
                        Sort.by(Sort.Direction.DESC, "occurredAt").and(Sort.by(Sort.Direction.DESC, "id")))));
    }
}
