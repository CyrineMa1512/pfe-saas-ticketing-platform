package com.pfesaas.platform.ticket;

import com.pfesaas.platform.identity.UserStatus;
import com.pfesaas.platform.identity.persistence.UserRepository;
import com.pfesaas.platform.membership.MembershipRole;
import com.pfesaas.platform.membership.MembershipStatus;
import com.pfesaas.platform.membership.persistence.MembershipJpaEntity;
import com.pfesaas.platform.membership.persistence.MembershipRepository;
import com.pfesaas.platform.shared.exception.AccessDeniedDomainException;
import com.pfesaas.platform.shared.exception.EntityNotFoundException;
import com.pfesaas.platform.tenant.TenantStatus;
import com.pfesaas.platform.tenant.persistence.TenantJpaEntity;
import com.pfesaas.platform.tenant.persistence.TenantRepository;
import com.pfesaas.platform.tenant.security.TenantContext;
import com.pfesaas.platform.tenant.security.TenantContextHolder;
import com.pfesaas.platform.ticket.persistence.TicketJpaEntity;
import com.pfesaas.platform.ticket.persistence.TicketRepository;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TicketAccessService {

    private final TenantRepository tenantRepository;
    private final MembershipRepository membershipRepository;
    private final UserRepository userRepository;
    private final TicketRepository ticketRepository;

    public TicketAccessService(
            TenantRepository tenantRepository,
            MembershipRepository membershipRepository,
            UserRepository userRepository,
            TicketRepository ticketRepository) {
        this.tenantRepository = tenantRepository;
        this.membershipRepository = membershipRepository;
        this.userRepository = userRepository;
        this.ticketRepository = ticketRepository;
    }

    @Transactional(readOnly = true)
    public TicketActorContext currentActor() {
        return currentActor(TenantContextHolder.requireContext());
    }

    @Transactional
    public TicketActorContext lockWritableTenantAndGetActor() {
        TenantContext context = TenantContextHolder.requireContext();
        TenantJpaEntity tenant = tenantRepository.findByIdForUpdate(context.tenantId())
                .orElseThrow(() -> new EntityNotFoundException("Tenant"));
        if (tenant.toDomain().status() != TenantStatus.ACTIVE) {
            throw new AccessDeniedDomainException();
        }
        return currentActor(context);
    }

    public TicketJpaEntity findTicketForActor(UUID ticketId, TicketActorContext actor) {
        return findTicket(ticketId, actor, false);
    }

    public TicketJpaEntity lockTicketForActor(UUID ticketId, TicketActorContext actor) {
        return findTicket(ticketId, actor, true);
    }

    private TicketJpaEntity findTicket(UUID ticketId, TicketActorContext actor, boolean lock) {
        if (actor.role() == MembershipRole.USER) {
            return (lock
                            ? ticketRepository.findByIdAndTenantIdAndCreatorMembershipIdForUpdate(
                                    ticketId, actor.tenantId(), actor.membershipId())
                            : ticketRepository.findByIdAndTenantIdAndCreatorMembershipId(
                                    ticketId, actor.tenantId(), actor.membershipId()))
                    .orElseThrow(TicketNotFoundException::new);
        }
        return (lock
                        ? ticketRepository.findByIdAndTenantIdForUpdate(ticketId, actor.tenantId())
                        : ticketRepository.findByIdAndTenantId(ticketId, actor.tenantId()))
                .orElseThrow(TicketNotFoundException::new);
    }

    private TicketActorContext currentActor(TenantContext context) {
        if (!userRepository.existsByIdAndStatus(context.userId(), UserStatus.ACTIVE)) {
            throw new AccessDeniedDomainException();
        }
        MembershipJpaEntity membership = membershipRepository
                .findByUserIdAndTenantIdAndStatus(
                        context.userId(), context.tenantId(), MembershipStatus.ACTIVE)
                .orElseThrow(AccessDeniedDomainException::new);
        return new TicketActorContext(
                context.tenantId(),
                context.userId(),
                membership.toDomain().id(),
                membership.toDomain().role());
    }
}
