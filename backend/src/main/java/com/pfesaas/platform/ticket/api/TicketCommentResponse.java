package com.pfesaas.platform.ticket.api;

import com.pfesaas.platform.ticket.TicketComment;
import com.pfesaas.platform.ticket.TicketCommentView;
import com.pfesaas.platform.ticket.TicketCommentVisibility;
import java.time.Instant;
import java.util.UUID;

public record TicketCommentResponse(
        UUID id,
        String content,
        TicketCommentVisibility visibility,
        Instant createdAt,
        Instant updatedAt,
        TicketMemberSummaryResponse author) {

    public static TicketCommentResponse from(TicketCommentView view) {
        TicketComment comment = view.comment();
        return new TicketCommentResponse(
                comment.id(),
                comment.content(),
                comment.visibility(),
                comment.createdAt(),
                comment.updatedAt(),
                TicketMemberSummaryResponse.from(view.author()));
    }
}
