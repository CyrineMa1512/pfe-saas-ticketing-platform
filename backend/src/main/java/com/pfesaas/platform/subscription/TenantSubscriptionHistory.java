package com.pfesaas.platform.subscription;

import java.util.List;

public record TenantSubscriptionHistory(
        TenantSubscription currentSubscription, List<TenantSubscription> history) {

    public TenantSubscriptionHistory {
        history = List.copyOf(history);
    }
}
