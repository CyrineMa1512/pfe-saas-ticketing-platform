package com.pfesaas.platform.ticket;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record Ticket(
        UUID id,
        UUID tenantId,
        UUID creatorMembershipId,
        String title,
        String description,
        String category,
        TicketPriority priority,
        TicketStatus status,
        Instant createdAt,
        Instant updatedAt,
        Instant resolvedAt,
        Instant closedAt,
        UUID assignedMembershipId,
        Instant assignedAt) {

    public Ticket {
        Objects.requireNonNull(id, "id is required");
        Objects.requireNonNull(tenantId, "tenantId is required");
        Objects.requireNonNull(creatorMembershipId, "creatorMembershipId is required");
        title = requiredText(title, 200, "title");
        description = requiredText(description, 10000, "description");
        category = requiredText(category, 100, "category");
        Objects.requireNonNull(priority, "priority is required");
        Objects.requireNonNull(status, "status is required");
        Objects.requireNonNull(createdAt, "createdAt is required");
        Objects.requireNonNull(updatedAt, "updatedAt is required");
        if (updatedAt.isBefore(createdAt)
                || resolvedAt != null && resolvedAt.isBefore(createdAt)
                || resolvedAt != null && updatedAt.isBefore(resolvedAt)
                || closedAt != null && (resolvedAt == null || closedAt.isBefore(resolvedAt))) {
            throw new IllegalArgumentException("Ticket timestamps are inconsistent");
        }
        if (closedAt != null && updatedAt.isBefore(closedAt)) {
            throw new IllegalArgumentException("Ticket timestamps are inconsistent");
        }
        if ((assignedMembershipId == null) != (assignedAt == null)
                || assignedAt != null
                        && (assignedAt.isBefore(createdAt) || assignedAt.isAfter(updatedAt))) {
            throw new IllegalArgumentException("Ticket assignment and timestamps are inconsistent");
        }
        boolean validLifecycleTimestamps = switch (status) {
            case OPEN, IN_PROGRESS -> resolvedAt == null && closedAt == null;
            case RESOLVED -> resolvedAt != null && closedAt == null;
            case CLOSED -> resolvedAt != null && closedAt != null;
        };
        if (!validLifecycleTimestamps) {
            throw new IllegalArgumentException("Ticket status and lifecycle timestamps are inconsistent");
        }
    }

    public Ticket transitionTo(TicketStatus newStatus, Instant changedAt) {
        Objects.requireNonNull(newStatus, "newStatus is required");
        Objects.requireNonNull(changedAt, "changedAt is required");
        boolean allowed = switch (status) {
            case OPEN -> newStatus == TicketStatus.IN_PROGRESS || newStatus == TicketStatus.RESOLVED;
            case IN_PROGRESS -> newStatus == TicketStatus.OPEN || newStatus == TicketStatus.RESOLVED;
            case RESOLVED -> newStatus == TicketStatus.OPEN || newStatus == TicketStatus.CLOSED;
            case CLOSED -> false;
        };
        if (!allowed) {
            throw new TicketStateConflictException();
        }

        Instant newResolvedAt = resolvedAt;
        Instant newClosedAt = closedAt;
        if (newStatus == TicketStatus.RESOLVED) {
            newResolvedAt = changedAt;
        } else if (status == TicketStatus.RESOLVED && newStatus == TicketStatus.OPEN) {
            newResolvedAt = null;
        } else if (newStatus == TicketStatus.CLOSED) {
            newClosedAt = changedAt;
        }
        return new Ticket(
                id,
                tenantId,
                creatorMembershipId,
                title,
                description,
                category,
                priority,
                newStatus,
                createdAt,
                changedAt,
                newResolvedAt,
                newClosedAt,
                assignedMembershipId,
                assignedAt);
    }

    public Ticket assignTo(UUID membershipId, Instant changedAt) {
        Objects.requireNonNull(changedAt, "changedAt is required");
        if (status == TicketStatus.CLOSED) {
            throw new TicketClosedException();
        }
        if (membershipId == null) {
            return withAssignment(null, null, changedAt);
        }
        return withAssignment(membershipId, changedAt, changedAt);
    }

    public Ticket withDetails(
            String newTitle,
            String newDescription,
            String newCategory,
            TicketPriority newPriority,
            Instant changedAt) {
        Objects.requireNonNull(changedAt, "changedAt is required");
        if (status == TicketStatus.CLOSED) {
            throw new TicketClosedException();
        }
        return new Ticket(
                id,
                tenantId,
                creatorMembershipId,
                newTitle,
                newDescription,
                newCategory,
                newPriority,
                status,
                createdAt,
                changedAt,
                resolvedAt,
                closedAt,
                assignedMembershipId,
                assignedAt);
    }

    private Ticket withAssignment(UUID membershipId, Instant assignmentAt, Instant changedAt) {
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
                changedAt,
                resolvedAt,
                closedAt,
                membershipId,
                assignmentAt);
    }

    private static String requiredText(String value, int maximumLength, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " is required");
        }
        String normalized = value.strip();
        if (normalized.length() > maximumLength) {
            throw new IllegalArgumentException(fieldName + " cannot exceed " + maximumLength + " characters");
        }
        return normalized;
    }
}
