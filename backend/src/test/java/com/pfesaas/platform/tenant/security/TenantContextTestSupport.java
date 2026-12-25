package com.pfesaas.platform.tenant.security;

public final class TenantContextTestSupport {

    private TenantContextTestSupport() {
    }

    public static void setContext(TenantContext context) {
        TenantContextHolder.setContext(context);
    }

    public static void clear() {
        TenantContextHolder.clear();
    }
}
