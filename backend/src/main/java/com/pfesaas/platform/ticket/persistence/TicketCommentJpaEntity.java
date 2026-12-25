package com.pfesaas.platform.ticket.persistence;

import com.pfesaas.platform.ticket.TicketComment;
import com.pfesaas.platform.ticket.TicketCommentVisibility;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "ticket_comments")
public class TicketCommentJpaEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "ticket_id", nullable = false, updatable = false)
    private UUID ticketId;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "author_membership_id", nullable = false, updatable = false)
    private UUID authorMembershipId;

    @Column(name = "content", nullable = false, length = 5000)
    private String content;

    @Enumerated(EnumType.STRING)
    @Column(name = "visibility", nullable = false, length = 16)
    private TicketCommentVisibility visibility;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected TicketCommentJpaEntity() {
    }

    public static TicketCommentJpaEntity fromDomain(TicketComment comment) {
        TicketCommentJpaEntity entity = new TicketCommentJpaEntity();
        entity.id = comment.id();
        entity.ticketId = comment.ticketId();
        entity.tenantId = comment.tenantId();
        entity.authorMembershipId = comment.authorMembershipId();
        entity.content = comment.content();
        entity.visibility = comment.visibility();
        entity.createdAt = comment.createdAt();
        entity.updatedAt = comment.updatedAt();
        return entity;
    }

    public TicketComment toDomain() {
        return new TicketComment(
                id,
                tenantId,
                ticketId,
                authorMembershipId,
                content,
                visibility,
                createdAt,
                updatedAt);
    }
}
