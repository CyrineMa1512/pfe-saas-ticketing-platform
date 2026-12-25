package com.pfesaas.platform.subscription;

public class InvalidSubscriptionPeriodException extends RuntimeException {

    public InvalidSubscriptionPeriodException() {
        super("endAt must be after startAt");
    }
}
