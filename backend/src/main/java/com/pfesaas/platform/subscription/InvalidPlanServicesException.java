package com.pfesaas.platform.subscription;

public class InvalidPlanServicesException extends RuntimeException {

    public InvalidPlanServicesException() {
        super("Plan services must reference existing active catalog services");
    }
}
