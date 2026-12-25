package com.pfesaas.platform.subscription;

public class ActiveMemberQuotaExceededException extends RuntimeException {

    public ActiveMemberQuotaExceededException() {
        super("The active member quota for this tenant has been reached");
    }
}
