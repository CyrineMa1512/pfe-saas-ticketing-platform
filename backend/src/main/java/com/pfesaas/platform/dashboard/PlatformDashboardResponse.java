package com.pfesaas.platform.dashboard;

public record PlatformDashboardResponse(
        long totalTenants,
        long activeTenants,
        long suspendedTenants,
        long totalSubscriptions,
        long activeSubscriptions,
        long totalRegisteredUsers) {
}
