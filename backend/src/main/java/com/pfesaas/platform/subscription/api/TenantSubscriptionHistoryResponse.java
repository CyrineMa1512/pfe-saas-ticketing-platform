package com.pfesaas.platform.subscription.api;

import com.pfesaas.platform.subscription.TenantSubscriptionHistory;
import java.util.List;

public record TenantSubscriptionHistoryResponse(
        TenantSubscriptionResponse currentSubscription, List<TenantSubscriptionResponse> history) {

    public static TenantSubscriptionHistoryResponse from(TenantSubscriptionHistory history) {
        TenantSubscriptionResponse current = history.currentSubscription() == null
                ? null
                : TenantSubscriptionResponse.from(history.currentSubscription());
        return new TenantSubscriptionHistoryResponse(
                current,
                history.history().stream().map(TenantSubscriptionResponse::from).toList());
    }
}
