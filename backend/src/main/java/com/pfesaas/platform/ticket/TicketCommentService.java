package com.pfesaas.platform.ticket;

import com.pfesaas.platform.membership.MembershipRole;
import com.pfesaas.platform.notification.NotificationService;
import com.pfesaas.platform.notification.NotificationType;
import com.pfesaas.platform.shared.exception.AccessDeniedDomainException;
import com.pfesaas.platform.ticket.persistence.TicketCommentJpaEntity;
import com.pfesaas.platform.ticket.persistence.TicketCommentRepository;
import com.pfesaas.platform.ticket.persistence.TicketJpaEntity;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TicketCommentService {

    private final TicketAccessService ticketAccessService;
    private final TicketCommentRepository commentRepository;
    private final NotificationService notificationService;

    public TicketCommentService(
            TicketAccessService ticketAccessService,
            TicketCommentRepository commentRepository,
            NotificationService notificationService) {
        this.ticketAccessService = ticketAccessService;
        this.commentRepository = commentRepository;
        this.notificationService = notificationService;
    }

    @Transactional
    public TicketCommentView add(
            UUID ticketId, String content, TicketCommentVisibility visibility) {
        TicketActorContext actor = ticketAccessService.lockWritableTenantAndGetActor();
        if (actor.role() == MembershipRole.USER && visibility != TicketCommentVisibility.PUBLIC) {
            throw new AccessDeniedDomainException();
        }
        if (actor.role() != MembershipRole.USER
                && actor.role() != MembershipRole.AGENT_SUPPORT
                && actor.role() != MembershipRole.TENANT_ADMIN) {
            throw new AccessDeniedDomainException();
        }
        TicketJpaEntity ticket = ticketAccessService.lockTicketForActor(ticketId, actor);
        if (ticket.toDomain().status() == TicketStatus.CLOSED) {
            throw new TicketClosedException();
        }
        Instant now = Instant.now();
        TicketComment comment = new TicketComment(
                UUID.randomUUID(),
                actor.tenantId(),
                ticketId,
                actor.membershipId(),
                content,
                visibility,
                now,
                now);
        TicketComment saved = commentRepository
                .saveAndFlush(TicketCommentJpaEntity.fromDomain(comment))
                .toDomain();
        if (visibility == TicketCommentVisibility.PUBLIC) {
            notificationService.notifyTicketCreator(
                    actor.tenantId(),
                    ticket.toDomain().creatorMembershipId(),
                    actor.userId(),
                    NotificationType.TICKET_COMMENT,
                    ticketId);
        }
        return commentRepository
                .findCommentViewById(actor.tenantId(), ticketId, saved.id())
                .map(TicketCommentService::toView)
                .orElseThrow(TicketNotFoundException::new);
    }

    @Transactional(readOnly = true)
    public Page<TicketCommentView> list(UUID ticketId, Pageable pageable) {
        TicketActorContext actor = ticketAccessService.currentActor();
        ticketAccessService.findTicketForActor(ticketId, actor);
        boolean includeInternal = actor.role() == MembershipRole.AGENT_SUPPORT
                || actor.role() == MembershipRole.TENANT_ADMIN;
        return commentRepository
                .findVisibleComments(actor.tenantId(), ticketId, includeInternal, pageable)
                .map(TicketCommentService::toView);
    }

    private static TicketCommentView toView(TicketCommentViewProjection projection) {
        return new TicketCommentView(
                new TicketComment(
                        projection.id(),
                        projection.tenantId(),
                        projection.ticketId(),
                        projection.authorMembershipId(),
                        projection.content(),
                        projection.visibility(),
                        projection.createdAt(),
                        projection.updatedAt()),
                new TicketMemberInfo(
                        projection.authorMembershipId(),
                        projection.authorDisplayName(),
                        projection.authorEmail()));
    }
}
