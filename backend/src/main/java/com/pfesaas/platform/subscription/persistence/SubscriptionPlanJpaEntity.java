package com.pfesaas.platform.subscription.persistence;

import com.pfesaas.platform.catalog.persistence.CatalogServiceJpaEntity;
import com.pfesaas.platform.subscription.BillingInterval;
import com.pfesaas.platform.subscription.SubscriptionPlan;
import com.pfesaas.platform.subscription.SubscriptionPlanStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Entity
@Table(name = "subscription_plans")
public class SubscriptionPlanJpaEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Column(name = "description", nullable = false, length = 2000)
    private String description;

    @Column(name = "price", nullable = false, precision = 12, scale = 2)
    private BigDecimal price;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(name = "billing_interval", nullable = false, length = 16)
    private BillingInterval billingInterval;

    @Column(name = "max_open_tickets", nullable = false)
    private int maxOpenTickets;

    @Column(name = "max_active_members", nullable = false)
    private int maxActiveMembers;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private SubscriptionPlanStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "subscription_plan_services",
            joinColumns = @JoinColumn(name = "plan_id"),
            inverseJoinColumns = @JoinColumn(name = "service_id"))
    private Set<CatalogServiceJpaEntity> services;

    protected SubscriptionPlanJpaEntity() {
    }

    public static SubscriptionPlanJpaEntity fromDomain(
            SubscriptionPlan plan, Set<CatalogServiceJpaEntity> services) {
        SubscriptionPlanJpaEntity entity = new SubscriptionPlanJpaEntity();
        entity.id = plan.id();
        entity.name = plan.name();
        entity.description = plan.description();
        entity.price = plan.price();
        entity.currency = plan.currency();
        entity.billingInterval = plan.billingInterval();
        entity.maxOpenTickets = plan.maxOpenTickets();
        entity.maxActiveMembers = plan.maxActiveMembers();
        entity.status = plan.status();
        entity.createdAt = plan.createdAt();
        entity.updatedAt = plan.updatedAt();
        entity.services = services;
        return entity;
    }

    public SubscriptionPlan toDomain() {
        Set<UUID> serviceIds = services.stream()
                .map(CatalogServiceJpaEntity::getId)
                .collect(Collectors.toUnmodifiableSet());
        return new SubscriptionPlan(
                id,
                name,
                description,
                price,
                currency,
                billingInterval,
                maxOpenTickets,
                maxActiveMembers,
                serviceIds,
                status,
                createdAt,
                updatedAt);
    }

    public Set<CatalogServiceJpaEntity> getServices() {
        return services;
    }

    public UUID getId() {
        return id;
    }

    public SubscriptionPlanStatus getStatus() {
        return status;
    }

    public int getMaxOpenTickets() {
        return maxOpenTickets;
    }

    public int getMaxActiveMembers() {
        return maxActiveMembers;
    }

    public void update(SubscriptionPlan plan, Set<CatalogServiceJpaEntity> newServices) {
        name = plan.name();
        description = plan.description();
        price = plan.price();
        currency = plan.currency();
        billingInterval = plan.billingInterval();
        maxOpenTickets = plan.maxOpenTickets();
        maxActiveMembers = plan.maxActiveMembers();
        status = plan.status();
        updatedAt = plan.updatedAt();
        services = newServices;
    }
}
