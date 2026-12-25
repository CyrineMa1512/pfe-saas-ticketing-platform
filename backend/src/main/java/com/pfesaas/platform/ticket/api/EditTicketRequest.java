package com.pfesaas.platform.ticket.api;

import com.pfesaas.platform.ticket.TicketPriority;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record EditTicketRequest(
        @Pattern(regexp = ".*\\S.*") @Size(max = 200) String title,
        @Pattern(regexp = ".*\\S.*") @Size(max = 10000) String description,
        @Pattern(regexp = ".*\\S.*") @Size(max = 100) String category,
        TicketPriority priority) {
}
