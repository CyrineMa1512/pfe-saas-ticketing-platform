package com.pfesaas.platform.shared.exception;

public class LastTenantAdminException extends RuntimeException {

    public LastTenantAdminException() {
        super("A tenant must retain at least one active Tenant Admin");
    }
}
