package com.pfesaas.platform.tenant.security;

import com.pfesaas.platform.shared.exception.AccessDeniedDomainException;

public final class TenantContextHolder {

    private static final ThreadLocal<TenantContext> CONTEXT = new ThreadLocal<>();

    private TenantContextHolder() {
    }

    public static TenantContext getContext() {
        return CONTEXT.get();
    }

    public static TenantContext requireContext() {
        TenantContext context = CONTEXT.get();
        if (context == null) {
            throw new AccessDeniedDomainException();
        }
        return context;
    }

    static void setContext(TenantContext context) {
        CONTEXT.set(context);
    }

    public static void clear() {
        CONTEXT.remove();
    }
}
