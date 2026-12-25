package com.pfesaas.platform.ticket.api;

import com.pfesaas.platform.ticket.TicketCommentView;
import java.util.List;
import org.springframework.data.domain.Page;

public record TicketCommentPageResponse(
        List<TicketCommentResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean last) {

    public static TicketCommentPageResponse from(Page<TicketCommentView> comments) {
        return new TicketCommentPageResponse(
                comments.getContent().stream().map(TicketCommentResponse::from).toList(),
                comments.getNumber(),
                comments.getSize(),
                comments.getTotalElements(),
                comments.getTotalPages(),
                comments.isLast());
    }
}
