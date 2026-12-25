package com.pfesaas.platform.ticket;

import com.pfesaas.platform.audit.AuditAction;
import com.pfesaas.platform.audit.AuditEventService;
import com.pfesaas.platform.membership.MembershipRole;
import com.pfesaas.platform.membership.persistence.MembershipJpaEntity;
import com.pfesaas.platform.membership.persistence.MembershipRepository;
import com.pfesaas.platform.membership.MembershipStatus;
import com.pfesaas.platform.notification.NotificationService;
import com.pfesaas.platform.notification.NotificationType;
import com.pfesaas.platform.shared.exception.AccessDeniedDomainException;
import com.pfesaas.platform.subscription.OpenTicketQuotaService;
import com.pfesaas.platform.ticket.persistence.TicketJpaEntity;
import com.pfesaas.platform.ticket.persistence.TicketRepository;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TicketManagementService {

    private final TicketRepository ticketRepository;
    private final TicketAccessService ticketAccessService;
    private final MembershipRepository membershipRepository;
    private final OpenTicketQuotaService openTicketQuotaService;
    private final AuditEventService auditEventService;
    private final NotificationService notificationService;

    public TicketManagementService(
            TicketRepository ticketRepository,
            TicketAccessService ticketAccessService,
            MembershipRepository membershipRepository,
            OpenTicketQuotaService openTicketQuotaService,
            AuditEventService auditEventService,
            NotificationService notificationService) {
        this.ticketRepository = ticketRepository;
        this.ticketAccessService = ticketAccessService;
        this.membershipRepository = membershipRepository;
        this.openTicketQuotaService = openTicketQuotaService;
        this.auditEventService = auditEventService;
        this.notificationService = notificationService;
    }

    @Transactional
    public Ticket create(String title, String description, String category, TicketPriority priority) {
        TicketActorContext actor = ticketAccessService.lockWritableTenantAndGetActor();
        if (actor.role() != MembershipRole.USER) {
            throw new AccessDeniedDomainException();
        }

        openTicketQuotaService.requireAvailableOpenTicketCapacity(actor.tenantId());
        Instant now = Instant.now();
        Ticket ticket = new Ticket(
                UUID.randomUUID(),
                actor.tenantId(),
                actor.membershipId(),
                title,
                description,
                category,
                priority,
                TicketStatus.OPEN,
                now,
                now,
                null,
                null,
                null,
                null);
        Ticket saved = ticketRepository.saveAndFlush(TicketJpaEntity.fromDomain(ticket)).toDomain();
        auditEventService.record(
                actor.userId(),
                actor.tenantId(),
                AuditAction.TICKET_CREATED,
                "TICKET",
                saved.id(),
                false,
                java.util.Map.of("category", saved.category(), "priority", saved.priority().name()));
        return saved;
    }

    @Transactional(readOnly = true)
    public Page<Ticket> list(
            TicketStatus status,
            TicketPriority priority,
            String category,
            String search,
            UUID assignedMembershipId,
            Pageable pageable) {
        TicketActorContext actor = ticketAccessService.currentActor();
        String normalizedSearch = search == null ? "" : search;
        Page<TicketJpaEntity> tickets;
        if (actor.role() == MembershipRole.USER) {
            tickets = ticketRepository.findAllTenantTicketsCreatedByMembership(
                    actor.tenantId(),
                    actor.membershipId(),
                    status,
                    priority,
                    category,
                    assignedMembershipId,
                    normalizedSearch,
                    pageable);
        } else {
            tickets = ticketRepository.findAllTenantTickets(
                    actor.tenantId(), status, priority, category, assignedMembershipId, normalizedSearch, pageable);
        }
        return tickets.map(TicketJpaEntity::toDomain);
    }

    @Transactional(readOnly = true)
    public Ticket get(UUID ticketId) {
        Objects.requireNonNull(ticketId, "ticketId is required");
        TicketActorContext actor = ticketAccessService.currentActor();
        return ticketAccessService.findTicketForActor(ticketId, actor).toDomain();
    }

    @Transactional
    public Ticket changeStatus(UUID ticketId, TicketStatus newStatus) {
        Objects.requireNonNull(ticketId, "ticketId is required");
        Objects.requireNonNull(newStatus, "newStatus is required");
        TicketActorContext actor = ticketAccessService.lockWritableTenantAndGetActor();
        MembershipRole role = actor.role();
        TicketJpaEntity ticketEntity = ticketAccessService.lockTicketForActor(ticketId, actor);
        Ticket current = ticketEntity.toDomain();
        Ticket updated = current.transitionTo(newStatus, Instant.now());

        if (role == MembershipRole.USER
                && (current.status() != TicketStatus.RESOLVED
                        || newStatus != TicketStatus.OPEN && newStatus != TicketStatus.CLOSED)) {
            throw new AccessDeniedDomainException();
        }
        if (current.status() == TicketStatus.RESOLVED && newStatus == TicketStatus.OPEN) {
            openTicketQuotaService.requireOpenTicketCapacityForReopening(actor.tenantId());
        }

        ticketEntity.updateFrom(updated);
        Ticket saved = ticketRepository.saveAndFlush(ticketEntity).toDomain();
        AuditAction action = newStatus == TicketStatus.RESOLVED
                ? AuditAction.TICKET_RESOLVED
                : newStatus == TicketStatus.CLOSED ? AuditAction.TICKET_CLOSED : AuditAction.TICKET_STATUS_CHANGED;
        auditEventService.record(
                actor.userId(),
                actor.tenantId(),
                action,
                "TICKET",
                saved.id(),
                false,
                java.util.Map.of("fromStatus", current.status().name(), "toStatus", saved.status().name()));
        notificationService.notifyTicketCreator(
                actor.tenantId(),
                saved.creatorMembershipId(),
                actor.userId(),
                NotificationType.TICKET_STATUS_CHANGED,
                saved.id());
        return saved;
    }

    @Transactional
    public Ticket changeAssignment(UUID ticketId, UUID assignedMembershipId) {
        TicketActorContext actor = ticketAccessService.lockWritableTenantAndGetActor();
        if (actor.role() != MembershipRole.TENANT_ADMIN) {
            throw new AccessDeniedDomainException();
        }
        TicketJpaEntity ticketEntity = ticketAccessService.lockTicketForActor(ticketId, actor);
        Ticket current = ticketEntity.toDomain();
        UUID assignedAgentUserId = null;
        if (assignedMembershipId != null) {
            MembershipJpaEntity assignee = membershipRepository
                    .findByIdAndTenantIdForUpdate(assignedMembershipId, actor.tenantId())
                    .orElseThrow(TicketNotFoundException::new);
            if (assignee.toDomain().status() != MembershipStatus.ACTIVE
                    || assignee.toDomain().role() != MembershipRole.AGENT_SUPPORT) {
                throw new TicketAssignmentConflictException();
            }
            assignedAgentUserId = assignee.toDomain().userId();
        }
        if (current.status() == TicketStatus.CLOSED) {
            throw new TicketClosedException();
        }
        if (Objects.equals(current.assignedMembershipId(), assignedMembershipId)) {
            return current;
        }
        Ticket updated = current.assignTo(assignedMembershipId, Instant.now());
        ticketEntity.updateFrom(updated);
        Ticket saved = ticketRepository.saveAndFlush(ticketEntity).toDomain();
        AuditAction action = assignedMembershipId == null
                ? AuditAction.TICKET_UNASSIGNED
                : current.assignedMembershipId() == null
                        ? AuditAction.TICKET_ASSIGNED
                        : AuditAction.TICKET_REASSIGNED;
        auditEventService.record(
                actor.userId(),
                actor.tenantId(),
                action,
                "TICKET",
                saved.id(),
                false,
                assignmentMetadata(current.assignedMembershipId(), assignedMembershipId));
        if (assignedMembershipId != null) {
            notificationService.notifyAssignedAgent(
                    actor.tenantId(), assignedAgentUserId, actor.userId(), saved.id());
        }
        return saved;
    }

    @Transactional
    public Ticket claim(UUID ticketId) {
        TicketActorContext actor = ticketAccessService.lockWritableTenantAndGetActor();
        if (actor.role() != MembershipRole.AGENT_SUPPORT) {
            throw new AccessDeniedDomainException();
        }
        TicketJpaEntity ticketEntity = ticketAccessService.lockTicketForActor(ticketId, actor);
        Ticket current = ticketEntity.toDomain();
        if (current.assignedMembershipId() != null) {
            throw new TicketAssignmentConflictException();
        }
        Ticket updated = current.assignTo(actor.membershipId(), Instant.now());
        ticketEntity.updateFrom(updated);
        Ticket saved = ticketRepository.saveAndFlush(ticketEntity).toDomain();
        auditEventService.record(
                actor.userId(),
                actor.tenantId(),
                AuditAction.TICKET_CLAIMED,
                "TICKET",
                saved.id(),
                false,
                java.util.Map.of("assignedMembershipId", actor.membershipId().toString()));
        return saved;
    }

    @Transactional
    public Ticket release(UUID ticketId) {
        TicketActorContext actor = ticketAccessService.lockWritableTenantAndGetActor();
        if (actor.role() != MembershipRole.AGENT_SUPPORT) {
            throw new AccessDeniedDomainException();
        }
        TicketJpaEntity ticketEntity = ticketAccessService.lockTicketForActor(ticketId, actor);
        Ticket current = ticketEntity.toDomain();
        if (current.assignedMembershipId() == null) {
            throw new TicketAssignmentConflictException();
        }
        if (!current.assignedMembershipId().equals(actor.membershipId())) {
            throw new AccessDeniedDomainException();
        }
        Ticket updated = current.assignTo(null, Instant.now());
        ticketEntity.updateFrom(updated);
        Ticket saved = ticketRepository.saveAndFlush(ticketEntity).toDomain();
        auditEventService.record(
                actor.userId(),
                actor.tenantId(),
                AuditAction.TICKET_RELEASED,
                "TICKET",
                saved.id(),
                false,
                java.util.Map.of("releasedMembershipId", actor.membershipId().toString()));
        return saved;
    }

    @Transactional
    public Ticket edit(
            UUID ticketId,
            String title,
            String description,
            String category,
            TicketPriority priority) {
        TicketActorContext actor = ticketAccessService.lockWritableTenantAndGetActor();
        TicketJpaEntity ticketEntity = ticketAccessService.lockTicketForActor(ticketId, actor);
        Ticket current = ticketEntity.toDomain();
        if (current.status() == TicketStatus.CLOSED) {
            throw new TicketClosedException();
        }
        boolean user = actor.role() == MembershipRole.USER;
        if (!user && actor.role() != MembershipRole.TENANT_ADMIN
                && actor.role() != MembershipRole.AGENT_SUPPORT) {
            throw new AccessDeniedDomainException();
        }
        if (user && current.status() != TicketStatus.OPEN) {
            throw new AccessDeniedDomainException();
        }
        if (!user && (title != null || description != null)) {
            throw new AccessDeniedDomainException();
        }
        String updatedTitle = title == null ? current.title() : title;
        String updatedDescription = description == null ? current.description() : description;
        String updatedCategory = category == null ? current.category() : category;
        TicketPriority updatedPriority = priority == null ? current.priority() : priority;
        if (title == null && description == null && category == null && priority == null) {
            throw new InvalidTicketRequestException();
        }
        java.util.List<String> changedFields = new java.util.ArrayList<>();
        if (title != null && !current.title().equals(title)) {
            changedFields.add("title");
        }
        if (description != null && !current.description().equals(description)) {
            changedFields.add("description");
        }
        if (category != null && !current.category().equals(category)) {
            changedFields.add("category");
        }
        if (priority != null && current.priority() != priority) {
            changedFields.add("priority");
        }
        Ticket updated = current.withDetails(
                updatedTitle, updatedDescription, updatedCategory, updatedPriority, Instant.now());
        ticketEntity.updateFrom(updated);
        Ticket saved = ticketRepository.saveAndFlush(ticketEntity).toDomain();
        auditEventService.record(
                actor.userId(),
                actor.tenantId(),
                AuditAction.TICKET_EDITED,
                "TICKET",
                saved.id(),
                false,
                java.util.Map.of("changedFields", String.join(",", changedFields)));
        return saved;
    }

    private java.util.Map<String, String> assignmentMetadata(UUID previousMembershipId, UUID nextMembershipId) {
        java.util.Map<String, String> metadata = new java.util.HashMap<>();
        if (previousMembershipId != null) {
            metadata.put("previousAssignedMembershipId", previousMembershipId.toString());
        }
        if (nextMembershipId != null) {
            metadata.put("assignedMembershipId", nextMembershipId.toString());
        }
        return java.util.Map.copyOf(metadata);
    }

}
