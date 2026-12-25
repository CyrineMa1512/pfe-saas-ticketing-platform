package com.pfesaas.platform.subscription;

public class InactiveSubscriptionPlanException extends RuntimeException {

    public InactiveSubscriptionPlanException() {
        super("The selected subscription plan is inactive");
    }
}
