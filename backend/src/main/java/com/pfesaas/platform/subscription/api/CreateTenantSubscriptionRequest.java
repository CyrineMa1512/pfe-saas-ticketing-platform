package com.pfesaas.platform.subscription.api;

import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.UUID;

public record CreateTenantSubscriptionRequest(
        @NotNull UUID planId, @NotNull Instant startAt, Instant endAt) {
}
