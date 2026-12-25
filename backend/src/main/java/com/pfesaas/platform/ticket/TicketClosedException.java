package com.pfesaas.platform.ticket;

public class TicketClosedException extends RuntimeException {

    public TicketClosedException() {
        super("Closed tickets cannot be changed");
    }
}
