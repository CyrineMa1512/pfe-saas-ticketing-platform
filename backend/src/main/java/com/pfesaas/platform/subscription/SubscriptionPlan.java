package com.pfesaas.platform.subscription;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

public record SubscriptionPlan(
        UUID id,
        String name,
        String description,
        BigDecimal price,
        String currency,
        BillingInterval billingInterval,
        int maxOpenTickets,
        int maxActiveMembers,
        Set<UUID> serviceIds,
        SubscriptionPlanStatus status,
        Instant createdAt,
        Instant updatedAt) {

    public SubscriptionPlan {
        Objects.requireNonNull(id, "id is required");
        name = requiredText(name, 120, "name");
        description = requiredText(description, 2000, "description");
        Objects.requireNonNull(price, "price is required");
        if (price.signum() < 0) {
            throw new IllegalArgumentException("price cannot be negative");
        }
        try {
            price = price.setScale(2, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException exception) {
            throw new IllegalArgumentException("price cannot have more than two decimal places", exception);
        }
        if (price.precision() > 12) {
            throw new IllegalArgumentException("price exceeds the supported precision");
        }
        if (currency == null || !currency.matches("[A-Z]{3}")) {
            throw new IllegalArgumentException("currency must be a three-letter uppercase ISO code");
        }
        Objects.requireNonNull(billingInterval, "billingInterval is required");
        if (maxOpenTickets < 0 || maxActiveMembers < 0) {
            throw new IllegalArgumentException("quotas cannot be negative");
        }
        serviceIds = Set.copyOf(Objects.requireNonNull(serviceIds, "serviceIds is required"));
        Objects.requireNonNull(status, "status is required");
        Objects.requireNonNull(createdAt, "createdAt is required");
        Objects.requireNonNull(updatedAt, "updatedAt is required");
        if (updatedAt.isBefore(createdAt)) {
            throw new IllegalArgumentException("updatedAt cannot be before createdAt");
        }
    }

    public SubscriptionPlan withDetails(
            String newName,
            String newDescription,
            BigDecimal newPrice,
            String newCurrency,
            BillingInterval newBillingInterval,
            int newMaxOpenTickets,
            int newMaxActiveMembers,
            Set<UUID> newServiceIds,
            Instant changedAt) {
        return new SubscriptionPlan(
                id,
                newName,
                newDescription,
                newPrice,
                newCurrency,
                newBillingInterval,
                newMaxOpenTickets,
                newMaxActiveMembers,
                newServiceIds,
                status,
                createdAt,
                changedAt);
    }

    public SubscriptionPlan withStatus(SubscriptionPlanStatus newStatus, Instant changedAt) {
        return new SubscriptionPlan(
                id,
                name,
                description,
                price,
                currency,
                billingInterval,
                maxOpenTickets,
                maxActiveMembers,
                serviceIds,
                newStatus,
                createdAt,
                changedAt);
    }

    private static String requiredText(String value, int maximumLength, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " is required");
        }
        String normalized = value.strip();
        if (normalized.length() > maximumLength) {
            throw new IllegalArgumentException(fieldName + " cannot exceed " + maximumLength + " characters");
        }
        return normalized;
    }
}
