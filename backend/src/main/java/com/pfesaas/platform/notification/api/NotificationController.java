package com.pfesaas.platform.notification.api;

import com.pfesaas.platform.identity.auth.security.AuthenticatedUserPrincipal;
import com.pfesaas.platform.membership.MembershipRole;
import com.pfesaas.platform.notification.NotificationService;
import com.pfesaas.platform.shared.exception.AccessDeniedDomainException;
import com.pfesaas.platform.tenant.security.TenantAuthorizationService;
import com.pfesaas.platform.tenant.security.TenantContext;
import com.pfesaas.platform.tenant.security.TenantContextHolder;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/notifications")
public class NotificationController {

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;

    private final NotificationService notificationService;
    private final TenantAuthorizationService authorizationService;

    public NotificationController(
            NotificationService notificationService, TenantAuthorizationService authorizationService) {
        this.notificationService = notificationService;
        this.authorizationService = authorizationService;
    }

    @GetMapping
    public NotificationPageResponse list(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID tenantId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        TenantContext context = requireTenantContext(principal, tenantId);
        validatePagination(page, size);
        return NotificationPageResponse.from(notificationService.list(
                context.userId(),
                context.tenantId(),
                PageRequest.of(
                        page,
                        size,
                        Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id")))));
    }

    @GetMapping("/unread-count")
    public UnreadNotificationCountResponse unreadCount(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal, @PathVariable UUID tenantId) {
        TenantContext context = requireTenantContext(principal, tenantId);
        return new UnreadNotificationCountResponse(
                notificationService.unreadCount(context.userId(), context.tenantId()));
    }

    @PatchMapping("/{notificationId}/read")
    public NotificationResponse markRead(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID tenantId,
            @PathVariable UUID notificationId) {
        TenantContext context = requireTenantContext(principal, tenantId);
        authorizationService.requireTenantWritable();
        return NotificationResponse.from(
                notificationService.markRead(context.userId(), context.tenantId(), notificationId));
    }

    @PatchMapping("/read-all")
    public ResponseEntity<Void> markAllRead(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal, @PathVariable UUID tenantId) {
        TenantContext context = requireTenantContext(principal, tenantId);
        authorizationService.requireTenantWritable();
        notificationService.markAllRead(context.userId(), context.tenantId());
        return ResponseEntity.noContent().build();
    }

    private TenantContext requireTenantContext(
            AuthenticatedUserPrincipal principal, UUID requestedTenantId) {
        TenantContext context = TenantContextHolder.requireContext();
        if (principal == null
                || !context.userId().equals(principal.userId())
                || !context.tenantId().equals(requestedTenantId)) {
            throw new AccessDeniedDomainException();
        }
        if (context.membershipRole() != MembershipRole.TENANT_ADMIN
                && context.membershipRole() != MembershipRole.AGENT_SUPPORT
                && context.membershipRole() != MembershipRole.USER) {
            throw new AccessDeniedDomainException();
        }
        if (authorizationService.hasPlatformSuperAdmin()) {
            throw new AccessDeniedDomainException();
        }
        authorizationService.requireActiveMembership();
        return context;
    }

    private void validatePagination(int page, int size) {
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid pagination values");
        }
    }
}
