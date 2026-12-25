package com.pfesaas.platform.ticket.api;

import com.pfesaas.platform.identity.auth.security.AuthenticatedUserPrincipal;
import com.pfesaas.platform.shared.exception.AccessDeniedDomainException;
import com.pfesaas.platform.tenant.security.TenantAuthorizationService;
import com.pfesaas.platform.tenant.security.TenantContext;
import com.pfesaas.platform.tenant.security.TenantContextHolder;
import com.pfesaas.platform.ticket.InvalidTicketRequestException;
import com.pfesaas.platform.ticket.TicketManagementService;
import com.pfesaas.platform.ticket.TicketCommentService;
import com.pfesaas.platform.ticket.TicketCommentView;
import com.pfesaas.platform.ticket.TicketPriority;
import com.pfesaas.platform.ticket.TicketStatus;
import com.pfesaas.platform.ticket.TicketDetailsService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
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
@RequestMapping("/api/v1/tenants/{tenantId}/tickets")
public class TicketController {

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_CATEGORY_LENGTH = 100;
    private static final int MAX_SEARCH_LENGTH = 200;

    private final TicketManagementService ticketManagementService;
    private final TicketDetailsService ticketDetailsService;
    private final TicketCommentService ticketCommentService;
    private final TenantAuthorizationService tenantAuthorizationService;

    public TicketController(
            TicketManagementService ticketManagementService,
            TicketDetailsService ticketDetailsService,
            TicketCommentService ticketCommentService,
            TenantAuthorizationService tenantAuthorizationService) {
        this.ticketManagementService = ticketManagementService;
        this.ticketDetailsService = ticketDetailsService;
        this.ticketCommentService = ticketCommentService;
        this.tenantAuthorizationService = tenantAuthorizationService;
    }

    @PostMapping
    public ResponseEntity<TicketResponse> create(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID tenantId,
            @Valid @RequestBody CreateTicketRequest request) {
        requireTenantContext(principal, tenantId);
        requireNotPlatformSuperAdmin();
        tenantAuthorizationService.requireActiveTenantUser();
        tenantAuthorizationService.requireTenantWritable();
        TicketResponse response = TicketResponse.from(ticketDetailsService.present(ticketManagementService.create(
                request.title(), request.description(), request.category(), request.priority())));
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    public TicketPageResponse list(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID tenantId,
            @RequestParam(required = false) TicketStatus status,
            @RequestParam(required = false) TicketPriority priority,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) UUID assignedAgentMembershipId,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String direction,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        requireTenantContext(principal, tenantId);
        requireNotPlatformSuperAdmin();
        tenantAuthorizationService.requireActiveMembership();
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new InvalidTicketRequestException();
        }
        String normalizedCategory = category == null || category.isBlank() ? null : category.strip();
        if (normalizedCategory != null && normalizedCategory.length() > MAX_CATEGORY_LENGTH) {
            throw new InvalidTicketRequestException();
        }
        String normalizedSearch = search == null || search.isBlank() ? null : search.strip();
        if (normalizedSearch != null && normalizedSearch.length() > MAX_SEARCH_LENGTH) {
            throw new InvalidTicketRequestException();
        }
        PageRequest pageable = PageRequest.of(
                page,
                size,
                ticketSort(sortBy, direction));
        return TicketPageResponse.from(
                ticketDetailsService.present(ticketManagementService.list(
                        status,
                        priority,
                        normalizedCategory,
                        normalizedSearch,
                        assignedAgentMembershipId,
                        pageable)));
    }

    @GetMapping("/{ticketId}")
    public TicketResponse get(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID tenantId,
            @PathVariable UUID ticketId) {
        requireTenantContext(principal, tenantId);
        requireNotPlatformSuperAdmin();
        tenantAuthorizationService.requireActiveMembership();
        return TicketResponse.from(ticketDetailsService.present(ticketManagementService.get(ticketId)));
    }

    @PatchMapping("/{ticketId}/status")
    public TicketResponse changeStatus(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID tenantId,
            @PathVariable UUID ticketId,
            @Valid @RequestBody ChangeTicketStatusRequest request) {
        requireTenantContext(principal, tenantId);
        requireNotPlatformSuperAdmin();
        tenantAuthorizationService.requireActiveMembership();
        tenantAuthorizationService.requireTenantWritable();
        return TicketResponse.from(ticketDetailsService.present(
                ticketManagementService.changeStatus(ticketId, request.status())));
    }

    @PatchMapping("/{ticketId}")
    public TicketResponse edit(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID tenantId,
            @PathVariable UUID ticketId,
            @Valid @RequestBody EditTicketRequest request) {
        requireTenantContext(principal, tenantId);
        requireNotPlatformSuperAdmin();
        tenantAuthorizationService.requireActiveMembership();
        tenantAuthorizationService.requireTenantWritable();
        return TicketResponse.from(ticketDetailsService.present(ticketManagementService.edit(
                ticketId,
                request.title(),
                request.description(),
                request.category(),
                request.priority())));
    }

    @PatchMapping("/{ticketId}/assignment")
    public TicketResponse changeAssignment(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID tenantId,
            @PathVariable UUID ticketId,
            @Valid @RequestBody ChangeTicketAssignmentRequest request) {
        requireTenantContext(principal, tenantId);
        requireNotPlatformSuperAdmin();
        tenantAuthorizationService.requireActiveMembership();
        tenantAuthorizationService.requireTenantWritable();
        return TicketResponse.from(ticketDetailsService.present(
                ticketManagementService.changeAssignment(ticketId, request.assignedMembershipId())));
    }

    @PatchMapping("/{ticketId}/claim")
    public TicketResponse claim(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID tenantId,
            @PathVariable UUID ticketId) {
        requireTenantContext(principal, tenantId);
        requireNotPlatformSuperAdmin();
        tenantAuthorizationService.requireActiveMembership();
        tenantAuthorizationService.requireTenantWritable();
        return TicketResponse.from(ticketDetailsService.present(ticketManagementService.claim(ticketId)));
    }

    @PatchMapping("/{ticketId}/release")
    public TicketResponse release(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID tenantId,
            @PathVariable UUID ticketId) {
        requireTenantContext(principal, tenantId);
        requireNotPlatformSuperAdmin();
        tenantAuthorizationService.requireActiveMembership();
        tenantAuthorizationService.requireTenantWritable();
        return TicketResponse.from(ticketDetailsService.present(ticketManagementService.release(ticketId)));
    }

    @PostMapping("/{ticketId}/comments")
    public ResponseEntity<TicketCommentResponse> addComment(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID tenantId,
            @PathVariable UUID ticketId,
            @Valid @RequestBody AddTicketCommentRequest request) {
        requireTenantContext(principal, tenantId);
        requireNotPlatformSuperAdmin();
        tenantAuthorizationService.requireActiveMembership();
        tenantAuthorizationService.requireTenantWritable();
        TicketCommentView comment =
                ticketCommentService.add(ticketId, request.content(), request.visibility());
        return ResponseEntity.status(HttpStatus.CREATED).body(TicketCommentResponse.from(comment));
    }

    @GetMapping("/{ticketId}/comments")
    public TicketCommentPageResponse listComments(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID tenantId,
            @PathVariable UUID ticketId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        requireTenantContext(principal, tenantId);
        requireNotPlatformSuperAdmin();
        tenantAuthorizationService.requireActiveMembership();
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new InvalidTicketRequestException();
        }
        PageRequest pageable = PageRequest.of(
                page,
                size,
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id")));
        return TicketCommentPageResponse.from(ticketCommentService.list(ticketId, pageable));
    }

    private Sort ticketSort(String sortBy, String direction) {
        Sort.Direction sortDirection = switch (direction.toLowerCase(java.util.Locale.ROOT)) {
            case "asc" -> Sort.Direction.ASC;
            case "desc" -> Sort.Direction.DESC;
            default -> throw new InvalidTicketRequestException();
        };
        String property = switch (sortBy) {
            case "createdAt" -> "createdAt";
            case "priority" -> "prioritySortOrder";
            case "updatedAt" -> "updatedAt";
            default -> throw new InvalidTicketRequestException();
        };
        Sort primary = Sort.by(sortDirection, property);
        return primary.and(Sort.by(sortDirection, "id"));
    }

    private void requireTenantContext(
            AuthenticatedUserPrincipal principal, UUID requestedTenantId) {
        TenantContext context = TenantContextHolder.requireContext();
        if (principal == null
                || !context.userId().equals(principal.userId())
                || !context.tenantId().equals(requestedTenantId)) {
            throw new AccessDeniedDomainException();
        }
    }

    private void requireNotPlatformSuperAdmin() {
        if (tenantAuthorizationService.hasPlatformSuperAdmin()) {
            throw new AccessDeniedDomainException();
        }
    }
}
