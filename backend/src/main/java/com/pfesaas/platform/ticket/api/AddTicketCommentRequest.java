package com.pfesaas.platform.ticket.api;

import com.pfesaas.platform.ticket.TicketCommentVisibility;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AddTicketCommentRequest(
        @NotBlank @Size(max = 5000) String content,
        @NotNull TicketCommentVisibility visibility) {
}
