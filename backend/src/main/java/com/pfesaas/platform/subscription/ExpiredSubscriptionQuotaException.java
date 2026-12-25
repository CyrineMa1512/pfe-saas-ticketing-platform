package com.pfesaas.platform.subscription;

public class ExpiredSubscriptionQuotaException extends RuntimeException {

    public ExpiredSubscriptionQuotaException() {
        super("The tenant subscription has expired");
    }
}
