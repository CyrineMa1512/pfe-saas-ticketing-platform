package com.pfesaas.platform.subscription;

public class ActiveSubscriptionConflictException extends RuntimeException {

    public ActiveSubscriptionConflictException() {
        super("The tenant already has an active subscription");
    }
}
