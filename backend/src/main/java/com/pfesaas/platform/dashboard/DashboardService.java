package com.pfesaas.platform.dashboard;

import com.pfesaas.platform.audit.AuditEventService;
import com.pfesaas.platform.audit.api.AuditEventResponse;
import com.pfesaas.platform.identity.persistence.UserRepository;
import com.pfesaas.platform.membership.MembershipStatus;
import com.pfesaas.platform.membership.persistence.MembershipRepository;
import com.pfesaas.platform.subscription.DashboardSubscriptionProjection;
import com.pfesaas.platform.subscription.TenantSubscriptionStatus;
import com.pfesaas.platform.subscription.persistence.TenantSubscriptionRepository;
import com.pfesaas.platform.tenant.TenantStatus;
import com.pfesaas.platform.tenant.persistence.TenantRepository;
import com.pfesaas.platform.tenant.security.TenantContext;
import com.pfesaas.platform.tenant.security.TenantContextHolder;
import com.pfesaas.platform.ticket.TicketPriority;
import com.pfesaas.platform.ticket.TicketPriorityCountProjection;
import com.pfesaas.platform.ticket.TicketStatus;
import com.pfesaas.platform.ticket.TicketStatusCountProjection;
import com.pfesaas.platform.ticket.TicketSummaryProjection;
import com.pfesaas.platform.ticket.persistence.TicketRepository;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DashboardService {

    private static final int RECENT_LIMIT = 5;

    private final MembershipRepository membershipRepository;
    private final TicketRepository ticketRepository;
    private final TenantSubscriptionRepository subscriptionRepository;
    private final TenantRepository tenantRepository;
    private final UserRepository userRepository;
    private final AuditEventService auditEventService;

    public DashboardService(
            MembershipRepository membershipRepository,
            TicketRepository ticketRepository,
            TenantSubscriptionRepository subscriptionRepository,
            TenantRepository tenantRepository,
            UserRepository userRepository,
            AuditEventService auditEventService) {
        this.membershipRepository = membershipRepository;
        this.ticketRepository = ticketRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.tenantRepository = tenantRepository;
        this.userRepository = userRepository;
        this.auditEventService = auditEventService;
    }

    @Transactional(readOnly = true)
    public TenantAdminDashboardResponse tenantAdmin() {
        TenantContext context = TenantContextHolder.requireContext();
        UUID tenantId = context.tenantId();
        Map<TicketStatus, Long> statusCounts = statusCounts(ticketRepository.countByStatusForTenant(tenantId));
        long openTickets = ticketRepository.countByTenantIdAndStatusIn(
                tenantId, List.of(TicketStatus.OPEN, TicketStatus.IN_PROGRESS));
        DashboardSubscriptionProjection subscription =
                subscriptionRepository.findDashboardSubscription(tenantId).orElse(null);
        DashboardSubscriptionResponse subscriptionResponse = DashboardSubscriptionResponse.from(subscription);
        int quotaMax = subscriptionResponse == null ? 0 : subscriptionResponse.maxOpenTickets();
        return new TenantAdminDashboardResponse(
                membershipRepository.countByTenantIdAndStatus(tenantId, MembershipStatus.ACTIVE),
                statusCounts,
                priorityCounts(ticketRepository.countByPriorityForTenant(tenantId)),
                openTickets,
                openTickets,
                quotaMax,
                subscriptionResponse,
                recentActivity(auditEventService.tenantHistory(tenantId, false, recentPage())
                        .getContent()));
    }

    @Transactional(readOnly = true)
    public AgentDashboardResponse agent() {
        TenantContext context = TenantContextHolder.requireContext();
        UUID tenantId = context.tenantId();
        UUID membershipId = activeMembershipId(context);
        return new AgentDashboardResponse(
                ticketRepository.countByTenantIdAndAssignedMembershipId(tenantId, membershipId),
                ticketRepository.countByTenantIdAndAssignedMembershipIdIsNull(tenantId),
                statusCounts(ticketRepository.countByStatusForTenant(tenantId)),
                recentTickets(ticketRepository.findRecentByAssignee(tenantId, membershipId, ticketPage())),
                recentActivity(auditEventService.tenantHistory(tenantId, true, recentPage())
                        .getContent()));
    }

    @Transactional(readOnly = true)
    public UserDashboardResponse user() {
        TenantContext context = TenantContextHolder.requireContext();
        UUID membershipId = activeMembershipId(context);
        return new UserDashboardResponse(
                ticketRepository.countByTenantIdAndCreatorMembershipId(context.tenantId(), membershipId),
                statusCounts(ticketRepository.countByStatusForCreator(context.tenantId(), membershipId)),
                recentTickets(ticketRepository.findRecentByCreator(
                        context.tenantId(), membershipId, ticketPage())));
    }

    @Transactional(readOnly = true)
    public PlatformDashboardResponse platform() {
        long totalTenants = tenantRepository.count();
        long activeTenants = tenantRepository.countByStatus(TenantStatus.ACTIVE);
        long suspendedTenants = tenantRepository.countByStatus(TenantStatus.SUSPENDED);
        return new PlatformDashboardResponse(
                totalTenants,
                activeTenants,
                suspendedTenants,
                subscriptionRepository.count(),
                subscriptionRepository.countByStatus(TenantSubscriptionStatus.ACTIVE),
                userRepository.count());
    }

    private UUID activeMembershipId(TenantContext context) {
        return membershipRepository
                .findByUserIdAndTenantIdAndStatus(context.userId(), context.tenantId(), MembershipStatus.ACTIVE)
                .map(entity -> entity.toDomain().id())
                .orElseThrow(com.pfesaas.platform.shared.exception.AccessDeniedDomainException::new);
    }

    private Map<TicketStatus, Long> statusCounts(List<TicketStatusCountProjection> rows) {
        EnumMap<TicketStatus, Long> counts = new EnumMap<>(TicketStatus.class);
        for (TicketStatus status : TicketStatus.values()) {
            counts.put(status, 0L);
        }
        rows.forEach(row -> counts.put(row.status(), row.count()));
        return counts;
    }

    private Map<TicketPriority, Long> priorityCounts(List<TicketPriorityCountProjection> rows) {
        EnumMap<TicketPriority, Long> counts = new EnumMap<>(TicketPriority.class);
        for (TicketPriority priority : TicketPriority.values()) {
            counts.put(priority, 0L);
        }
        rows.forEach(row -> counts.put(row.priority(), row.count()));
        return counts;
    }

    private List<TicketSummaryResponse> recentTickets(List<TicketSummaryProjection> tickets) {
        return tickets.stream().map(TicketSummaryResponse::from).toList();
    }

    private List<AuditEventResponse> recentActivity(List<com.pfesaas.platform.audit.AuditEvent> events) {
        return events.stream().map(AuditEventResponse::from).toList();
    }

    private PageRequest recentPage() {
        return PageRequest.of(
                0,
                RECENT_LIMIT,
                Sort.by(Sort.Direction.DESC, "occurredAt").and(Sort.by(Sort.Direction.DESC, "id")));
    }

    private PageRequest ticketPage() {
        return PageRequest.of(0, RECENT_LIMIT);
    }
}
