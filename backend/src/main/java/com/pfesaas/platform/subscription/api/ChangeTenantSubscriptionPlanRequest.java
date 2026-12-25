package com.pfesaas.platform.subscription.api;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record ChangeTenantSubscriptionPlanRequest(@NotNull UUID planId) {
}
