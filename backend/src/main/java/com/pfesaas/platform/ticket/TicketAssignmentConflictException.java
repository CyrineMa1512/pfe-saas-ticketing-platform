package com.pfesaas.platform.ticket;

public class TicketAssignmentConflictException extends RuntimeException {

    public TicketAssignmentConflictException() {
        super("The ticket assignment could not be changed");
    }
}
