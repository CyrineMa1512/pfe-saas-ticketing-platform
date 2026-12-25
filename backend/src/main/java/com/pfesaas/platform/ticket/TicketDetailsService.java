package com.pfesaas.platform.ticket;

import com.pfesaas.platform.ticket.persistence.TicketCommentRepository;
import com.pfesaas.platform.ticket.persistence.TicketRepository;
import com.pfesaas.platform.membership.MembershipRole;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TicketDetailsService {

    private final TicketRepository ticketRepository;
    private final TicketCommentRepository commentRepository;
    private final TicketAccessService ticketAccessService;

    public TicketDetailsService(
            TicketRepository ticketRepository,
            TicketCommentRepository commentRepository,
            TicketAccessService ticketAccessService) {
        this.ticketRepository = ticketRepository;
        this.commentRepository = commentRepository;
        this.ticketAccessService = ticketAccessService;
    }

    @Transactional(readOnly = true)
    public TicketView present(Ticket ticket) {
        return presentAll(List.of(ticket)).get(ticket.id());
    }

    @Transactional(readOnly = true)
    public Page<TicketView> present(Page<Ticket> tickets) {
        Map<UUID, TicketView> views = presentAll(tickets.getContent());
        return tickets.map(ticket -> views.get(ticket.id()));
    }

    private Map<UUID, TicketView> presentAll(List<Ticket> tickets) {
        if (tickets.isEmpty()) {
            return Map.of();
        }
        TicketActorContext actor = ticketAccessService.currentActor();
        if (tickets.stream().anyMatch(ticket -> !ticket.tenantId().equals(actor.tenantId()))) {
            throw new TicketNotFoundException();
        }
        boolean includeInternalComments = actor.role() == MembershipRole.AGENT_SUPPORT
                || actor.role() == MembershipRole.TENANT_ADMIN;
        UUID tenantId = tickets.get(0).tenantId();
        List<UUID> ticketIds = tickets.stream().map(Ticket::id).toList();
        Map<UUID, TicketMemberInfoProjection> members = new HashMap<>();
        for (TicketMemberInfoProjection projection :
                ticketRepository.findMemberInfoByTenantAndTicketIds(tenantId, ticketIds)) {
            members.put(projection.ticketId(), projection);
        }
        Map<UUID, TicketCommentActivityProjection> activity = new HashMap<>();
        for (TicketCommentActivityProjection projection :
                commentRepository.findActivityByTicketIds(tenantId, ticketIds, includeInternalComments)) {
            activity.put(projection.ticketId(), projection);
        }

        Map<UUID, TicketView> views = new HashMap<>();
        for (Ticket ticket : tickets) {
            TicketMemberInfoProjection member = members.get(ticket.id());
            if (member == null) {
                throw new TicketNotFoundException();
            }
            TicketCommentActivityProjection comments = activity.get(ticket.id());
            long commentCount = comments == null ? 0 : comments.commentCount();
            Instant latestComment = comments == null ? null : comments.latestCommentAt();
            Instant lastActivity = latestComment != null && latestComment.isAfter(ticket.updatedAt())
                    ? latestComment
                    : ticket.updatedAt();
            TicketMemberInfo assignedAgent = member.assignedMembershipId() == null
                    ? null
                    : new TicketMemberInfo(
                            member.assignedMembershipId(),
                            member.assignedDisplayName(),
                            member.assignedEmail());
            views.put(
                    ticket.id(),
                    new TicketView(
                            ticket,
                            new TicketMemberInfo(
                                    member.creatorMembershipId(),
                                    member.creatorDisplayName(),
                                    member.creatorEmail()),
                            assignedAgent,
                            commentCount,
                            lastActivity));
        }
        return views;
    }
}
