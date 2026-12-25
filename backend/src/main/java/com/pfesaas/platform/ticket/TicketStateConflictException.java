package com.pfesaas.platform.ticket;

public class TicketStateConflictException extends RuntimeException {

    public TicketStateConflictException() {
        super("The requested ticket status transition is not allowed");
    }
}
