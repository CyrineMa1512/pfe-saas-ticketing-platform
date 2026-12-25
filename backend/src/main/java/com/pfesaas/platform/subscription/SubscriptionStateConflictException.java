package com.pfesaas.platform.subscription;

public class SubscriptionStateConflictException extends RuntimeException {

    public SubscriptionStateConflictException() {
        super("The subscription is not active or cannot be ended at this time");
    }
}
