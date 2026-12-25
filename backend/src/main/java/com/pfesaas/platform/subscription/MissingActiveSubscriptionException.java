package com.pfesaas.platform.subscription;

public class MissingActiveSubscriptionException extends RuntimeException {

    public MissingActiveSubscriptionException() {
        super("An active subscription is required for this operation");
    }
}
