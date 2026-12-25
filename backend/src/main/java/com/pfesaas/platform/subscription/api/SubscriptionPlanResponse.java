package com.pfesaas.platform.subscription.api;

import com.pfesaas.platform.subscription.BillingInterval;
import com.pfesaas.platform.subscription.SubscriptionPlan;
import com.pfesaas.platform.subscription.SubscriptionPlanStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record SubscriptionPlanResponse(
        UUID id,
        String name,
        String description,
        BigDecimal price,
        String currency,
        BillingInterval billingInterval,
        int maxOpenTickets,
        int maxActiveMembers,
        List<UUID> serviceIds,
        SubscriptionPlanStatus status,
        Instant createdAt,
        Instant updatedAt) {

    public static SubscriptionPlanResponse from(SubscriptionPlan plan) {
        return new SubscriptionPlanResponse(
                plan.id(),
                plan.name(),
                plan.description(),
                plan.price(),
                plan.currency(),
                plan.billingInterval(),
                plan.maxOpenTickets(),
                plan.maxActiveMembers(),
                plan.serviceIds().stream().sorted().toList(),
                plan.status(),
                plan.createdAt(),
                plan.updatedAt());
    }
}
