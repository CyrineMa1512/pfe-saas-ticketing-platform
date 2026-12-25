package com.pfesaas.platform.subscription.api;

import com.pfesaas.platform.identity.auth.security.AuthenticatedUserPrincipal;
import com.pfesaas.platform.subscription.SubscriptionPlan;
import com.pfesaas.platform.subscription.SubscriptionPlanManagementService;
import com.pfesaas.platform.subscription.SubscriptionPlanStatus;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/platform/subscription-plans")
public class PlatformSubscriptionPlanController {

    private final SubscriptionPlanManagementService planManagementService;

    public PlatformSubscriptionPlanController(SubscriptionPlanManagementService planManagementService) {
        this.planManagementService = planManagementService;
    }

    @PostMapping
    public ResponseEntity<SubscriptionPlanResponse> create(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @Valid @RequestBody SaveSubscriptionPlanRequest request) {
        SubscriptionPlan plan = planManagementService.create(
                principal.userId(),
                request.name(),
                request.description(),
                request.price(),
                request.currency(),
                request.billingInterval(),
                request.maxOpenTickets(),
                request.maxActiveMembers(),
                request.serviceIds());
        return ResponseEntity.status(HttpStatus.CREATED).body(SubscriptionPlanResponse.from(plan));
    }

    @GetMapping
    public List<SubscriptionPlanResponse> list(@AuthenticationPrincipal AuthenticatedUserPrincipal principal) {
        return planManagementService.list(principal.userId()).stream()
                .map(SubscriptionPlanResponse::from)
                .toList();
    }

    @GetMapping("/{planId}")
    public SubscriptionPlanResponse get(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal, @PathVariable UUID planId) {
        return SubscriptionPlanResponse.from(planManagementService.get(principal.userId(), planId));
    }

    @PutMapping("/{planId}")
    public SubscriptionPlanResponse update(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID planId,
            @Valid @RequestBody SaveSubscriptionPlanRequest request) {
        SubscriptionPlan plan = planManagementService.update(
                principal.userId(),
                planId,
                request.name(),
                request.description(),
                request.price(),
                request.currency(),
                request.billingInterval(),
                request.maxOpenTickets(),
                request.maxActiveMembers(),
                request.serviceIds());
        return SubscriptionPlanResponse.from(plan);
    }

    @PatchMapping("/{planId}/activate")
    public SubscriptionPlanResponse activate(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal, @PathVariable UUID planId) {
        return changeStatus(principal, planId, SubscriptionPlanStatus.ACTIVE);
    }

    @PatchMapping("/{planId}/deactivate")
    public SubscriptionPlanResponse deactivate(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal, @PathVariable UUID planId) {
        return changeStatus(principal, planId, SubscriptionPlanStatus.INACTIVE);
    }

    private SubscriptionPlanResponse changeStatus(
            AuthenticatedUserPrincipal principal, UUID planId, SubscriptionPlanStatus status) {
        return SubscriptionPlanResponse.from(
                planManagementService.updateStatus(principal.userId(), planId, status));
    }
}
