package com.pfesaas.platform.ticket;

public class InvalidTicketRequestException extends RuntimeException {

    public InvalidTicketRequestException() {
        super("Invalid ticket request");
    }
}
