package com.pfesaas.platform.ticket.api;

import com.pfesaas.platform.ticket.TicketStatus;
import jakarta.validation.constraints.NotNull;

public record ChangeTicketStatusRequest(@NotNull TicketStatus status) {
}
