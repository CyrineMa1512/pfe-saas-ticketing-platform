package com.pfesaas.platform.subscription.api;

import com.pfesaas.platform.subscription.BillingInterval;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record SaveSubscriptionPlanRequest(
        @NotBlank @Size(max = 120) String name,
        @NotBlank @Size(max = 2000) String description,
        @NotNull @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal price,
        @NotBlank @Pattern(regexp = "[A-Z]{3}") String currency,
        @NotNull BillingInterval billingInterval,
        @NotNull @Min(0) Integer maxOpenTickets,
        @NotNull @Min(0) Integer maxActiveMembers,
        @NotNull List<@NotNull UUID> serviceIds) {
}
