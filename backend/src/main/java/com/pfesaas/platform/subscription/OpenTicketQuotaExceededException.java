package com.pfesaas.platform.subscription;

public class OpenTicketQuotaExceededException extends RuntimeException {

    public OpenTicketQuotaExceededException() {
        super("The open ticket quota for this tenant has been reached");
    }
}
