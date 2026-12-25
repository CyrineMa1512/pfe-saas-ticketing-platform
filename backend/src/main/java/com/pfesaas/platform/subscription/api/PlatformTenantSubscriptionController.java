package com.pfesaas.platform.subscription.api;

import com.pfesaas.platform.identity.auth.security.AuthenticatedUserPrincipal;
import com.pfesaas.platform.subscription.TenantSubscription;
import com.pfesaas.platform.subscription.TenantSubscriptionManagementService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/platform/tenants/{tenantId}/subscriptions")
public class PlatformTenantSubscriptionController {

    private final TenantSubscriptionManagementService subscriptionManagementService;

    public PlatformTenantSubscriptionController(TenantSubscriptionManagementService subscriptionManagementService) {
        this.subscriptionManagementService = subscriptionManagementService;
    }

    @PostMapping
    public ResponseEntity<TenantSubscriptionResponse> create(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID tenantId,
            @Valid @RequestBody CreateTenantSubscriptionRequest request) {
        TenantSubscription subscription = subscriptionManagementService.create(
                principal.userId(), tenantId, request.planId(), request.startAt(), request.endAt());
        return ResponseEntity.status(HttpStatus.CREATED).body(TenantSubscriptionResponse.from(subscription));
    }

    @GetMapping
    public TenantSubscriptionHistoryResponse history(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal, @PathVariable UUID tenantId) {
        return TenantSubscriptionHistoryResponse.from(
                subscriptionManagementService.historyForPlatform(principal.userId(), tenantId));
    }

    @PatchMapping("/{subscriptionId}/cancel")
    public TenantSubscriptionResponse cancel(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID tenantId,
            @PathVariable UUID subscriptionId) {
        return TenantSubscriptionResponse.from(
                subscriptionManagementService.cancel(principal.userId(), tenantId, subscriptionId));
    }

    @PatchMapping("/{subscriptionId}/change-plan")
    public TenantSubscriptionResponse changePlan(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID tenantId,
            @PathVariable UUID subscriptionId,
            @Valid @RequestBody ChangeTenantSubscriptionPlanRequest request) {
        return TenantSubscriptionResponse.from(subscriptionManagementService.changePlan(
                principal.userId(), tenantId, subscriptionId, request.planId()));
    }
}
