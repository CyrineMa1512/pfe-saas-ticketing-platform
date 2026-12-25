package com.pfesaas.platform.ticket.api;

import com.pfesaas.platform.ticket.TicketView;
import java.util.List;
import org.springframework.data.domain.Page;

public record TicketPageResponse(
        List<TicketResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean last) {

    public static TicketPageResponse from(Page<TicketView> tickets) {
        return new TicketPageResponse(
                tickets.getContent().stream().map(TicketResponse::from).toList(),
                tickets.getNumber(),
                tickets.getSize(),
                tickets.getTotalElements(),
                tickets.getTotalPages(),
                tickets.isLast());
    }
}
