package com.pfesaas.platform.membership.api;

import com.pfesaas.platform.identity.IdentityService;
import com.pfesaas.platform.identity.auth.security.AuthenticatedUserPrincipal;
import com.pfesaas.platform.membership.Membership;
import com.pfesaas.platform.membership.MembershipRole;
import com.pfesaas.platform.membership.MembershipService;
import com.pfesaas.platform.membership.MembershipStatus;
import com.pfesaas.platform.shared.exception.AccessDeniedDomainException;
import com.pfesaas.platform.tenant.security.TenantAuthorizationService;
import com.pfesaas.platform.tenant.security.TenantContext;
import com.pfesaas.platform.tenant.security.TenantContextHolder;
import jakarta.validation.Valid;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/members")
public class TenantMembershipController {

    private static final int DEFAULT_PAGE_SIZE = 25;
    private static final int MAX_PAGE_SIZE = 100;

    private final MembershipService membershipService;
    private final IdentityService identityService;
    private final TenantAuthorizationService tenantAuthorizationService;

    public TenantMembershipController(
            MembershipService membershipService,
            IdentityService identityService,
            TenantAuthorizationService tenantAuthorizationService) {
        this.membershipService = membershipService;
        this.identityService = identityService;
        this.tenantAuthorizationService = tenantAuthorizationService;
    }

    @GetMapping
    public TenantMemberPageResponse listMembers(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID tenantId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        TenantContext context = requireTenantContext(principal, tenantId);
        tenantAuthorizationService.requireActiveTenantAdmin();
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("Invalid pagination values");
        }
        return TenantMemberPageResponse.from(membershipService.listTenantMembers(
                principal.userId(), context.tenantId(), PageRequest.of(page, size)));
    }

    @PostMapping
    public ResponseEntity<TenantMemberResponse> addMember(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID tenantId,
            @Valid @RequestBody AddTenantMemberRequest request) {
        TenantContext context = requireTenantContext(principal, tenantId);
        tenantAuthorizationService.requireActiveTenantAdmin();
        tenantAuthorizationService.requireTenantWritable();
        Membership membership = membershipService.addMember(
                principal.userId(),
                request.userId(),
                context.tenantId(),
                request.role(),
                Instant.now());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(TenantMemberResponse.from(membership, identityService.getUser(membership.userId())));
    }

    @PatchMapping("/{membershipId}/role")
    public TenantMemberResponse changeRole(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID tenantId,
            @PathVariable UUID membershipId,
            @Valid @RequestBody ChangeTenantMemberRoleRequest request) {
        TenantContext context = requireTenantContext(principal, tenantId);
        tenantAuthorizationService.requireActiveTenantAdmin();
        tenantAuthorizationService.requireTenantWritable();
        Membership membership = membershipService.updateMemberRole(
                principal.userId(), context.tenantId(), membershipId, request.role(), Instant.now());
        return TenantMemberResponse.from(membership, identityService.getUser(membership.userId()));
    }

    @PatchMapping("/{membershipId}/suspend")
    public TenantMemberResponse suspendMember(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID tenantId,
            @PathVariable UUID membershipId) {
        return changeStatus(principal, tenantId, membershipId, MembershipStatus.SUSPENDED);
    }

    @PatchMapping("/{membershipId}/reactivate")
    public TenantMemberResponse reactivateMember(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID tenantId,
            @PathVariable UUID membershipId) {
        return changeStatus(principal, tenantId, membershipId, MembershipStatus.ACTIVE);
    }

    private TenantMemberResponse changeStatus(
            AuthenticatedUserPrincipal principal,
            UUID tenantId,
            UUID membershipId,
            MembershipStatus status) {
        TenantContext context = requireTenantContext(principal, tenantId);
        tenantAuthorizationService.requireActiveTenantAdmin();
        tenantAuthorizationService.requireTenantWritable();
        Membership membership = membershipService.updateMemberStatus(
                principal.userId(), context.tenantId(), membershipId, status, Instant.now());
        return TenantMemberResponse.from(membership, identityService.getUser(membership.userId()));
    }

    private TenantContext requireTenantContext(AuthenticatedUserPrincipal principal, UUID requestedTenantId) {
        TenantContext context = TenantContextHolder.requireContext();
        if (principal == null
                || !context.userId().equals(principal.userId())
                || !context.tenantId().equals(requestedTenantId)) {
            throw new AccessDeniedDomainException();
        }
        return context;
    }
}
