package com.pfesaas.platform.ticket.persistence;

import com.pfesaas.platform.ticket.Ticket;
import com.pfesaas.platform.ticket.TicketPriority;
import com.pfesaas.platform.ticket.TicketStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "tickets")
public class TicketJpaEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "creator_membership_id", nullable = false, updatable = false)
    private UUID creatorMembershipId;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "description", nullable = false, columnDefinition = "text")
    private String description;

    @Column(name = "category", nullable = false, length = 100)
    private String category;

    @Enumerated(EnumType.STRING)
    @Column(name = "priority", nullable = false, length = 16)
    private TicketPriority priority;

    @Column(name = "priority_sort_order", insertable = false, updatable = false)
    private short prioritySortOrder;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private TicketStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Column(name = "assigned_membership_id")
    private UUID assignedMembershipId;

    @Column(name = "assigned_at")
    private Instant assignedAt;

    protected TicketJpaEntity() {
    }

    public static TicketJpaEntity fromDomain(Ticket ticket) {
        TicketJpaEntity entity = new TicketJpaEntity();
        entity.id = ticket.id();
        entity.tenantId = ticket.tenantId();
        entity.creatorMembershipId = ticket.creatorMembershipId();
        entity.title = ticket.title();
        entity.description = ticket.description();
        entity.category = ticket.category();
        entity.priority = ticket.priority();
        entity.status = ticket.status();
        entity.createdAt = ticket.createdAt();
        entity.updatedAt = ticket.updatedAt();
        entity.resolvedAt = ticket.resolvedAt();
        entity.closedAt = ticket.closedAt();
        entity.assignedMembershipId = ticket.assignedMembershipId();
        entity.assignedAt = ticket.assignedAt();
        return entity;
    }

    public Ticket toDomain() {
        return new Ticket(
                id,
                tenantId,
                creatorMembershipId,
                title,
                description,
                category,
                priority,
                status,
                createdAt,
                updatedAt,
                resolvedAt,
                closedAt,
                assignedMembershipId,
                assignedAt);
    }

    public void updateFrom(Ticket ticket) {
        status = ticket.status();
        title = ticket.title();
        description = ticket.description();
        category = ticket.category();
        priority = ticket.priority();
        updatedAt = ticket.updatedAt();
        resolvedAt = ticket.resolvedAt();
        closedAt = ticket.closedAt();
        assignedMembershipId = ticket.assignedMembershipId();
        assignedAt = ticket.assignedAt();
    }
}
