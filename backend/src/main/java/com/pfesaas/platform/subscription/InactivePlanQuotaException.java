package com.pfesaas.platform.subscription;

public class InactivePlanQuotaException extends RuntimeException {

    public InactivePlanQuotaException() {
        super("The tenant subscription plan is inactive");
    }
}
