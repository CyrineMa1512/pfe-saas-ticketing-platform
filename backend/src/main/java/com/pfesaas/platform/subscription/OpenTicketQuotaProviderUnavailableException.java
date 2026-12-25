package com.pfesaas.platform.subscription;

public class OpenTicketQuotaProviderUnavailableException extends IllegalStateException {

    public OpenTicketQuotaProviderUnavailableException() {
        super("Open-ticket quota enforcement requires a ticket count provider");
    }
}
