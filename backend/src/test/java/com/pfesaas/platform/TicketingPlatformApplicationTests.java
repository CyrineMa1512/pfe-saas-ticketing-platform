package com.pfesaas.platform;

import com.pfesaas.platform.identity.persistence.PlatformRoleAssignmentRepository;
import com.pfesaas.platform.identity.persistence.UserRepository;
import com.pfesaas.platform.membership.persistence.MembershipRepository;
import com.pfesaas.platform.catalog.persistence.CatalogServiceRepository;
import com.pfesaas.platform.audit.persistence.AuditEventRepository;
import com.pfesaas.platform.notification.persistence.NotificationRepository;
import com.pfesaas.platform.subscription.persistence.SubscriptionPlanRepository;
import com.pfesaas.platform.subscription.persistence.TenantSubscriptionRepository;
import com.pfesaas.platform.ticket.persistence.TicketRepository;
import com.pfesaas.platform.ticket.persistence.TicketCommentRepository;
import com.pfesaas.platform.tenant.persistence.TenantRepository;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest(properties = {
        "spring.autoconfigure.exclude="
                + "org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration,"
                + "org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration,"
                + "org.springframework.boot.autoconfigure.flyway.FlywayAutoConfiguration,"
                + "org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration"
})
class TicketingPlatformApplicationTests {

    @MockitoBean
    private UserRepository userRepository;

    @MockitoBean
    private TenantRepository tenantRepository;

    @MockitoBean
    private MembershipRepository membershipRepository;

    @MockitoBean
    private PlatformRoleAssignmentRepository platformRoleAssignmentRepository;

    @MockitoBean
    private CatalogServiceRepository catalogServiceRepository;

    @MockitoBean
    private SubscriptionPlanRepository subscriptionPlanRepository;

    @MockitoBean
    private TenantSubscriptionRepository tenantSubscriptionRepository;

    @MockitoBean
    private TicketRepository ticketRepository;

    @MockitoBean
    private TicketCommentRepository ticketCommentRepository;

    @MockitoBean
    private AuditEventRepository auditEventRepository;

    @MockitoBean
    private NotificationRepository notificationRepository;

    @Test
    void contextLoads() {
    }
}
