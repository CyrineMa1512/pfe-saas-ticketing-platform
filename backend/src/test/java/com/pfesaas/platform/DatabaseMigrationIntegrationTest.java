package com.pfesaas.platform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

@EnabledIfEnvironmentVariable(named = "RUN_DATABASE_MIGRATION_TESTS", matches = "true")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class DatabaseMigrationIntegrationTest {

    @Autowired
    private Flyway flyway;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void appliesIdentityTenantSessionCatalogSubscriptionAuditTicketAndNotificationSchemaWithoutCreatingAccounts() {
        assertEquals(9, flyway.info().applied().length);

        Integer tableCount = jdbcTemplate.queryForObject(
                """
                SELECT count(*)
                FROM information_schema.tables
                WHERE table_schema = current_schema()
                  AND table_name IN (
                    'users',
                    'tenants',
                    'memberships',
                    'platform_role_assignments',
                    'spring_session',
                    'spring_session_attributes',
                    'catalog_services',
                    'subscription_plans',
                    'subscription_plan_services',
                    'tenant_subscriptions',
                    'tickets',
                    'ticket_comments',
                    'audit_events',
                    'notifications'
                  )
                """,
                Integer.class);
        assertEquals(14, tableCount);
        assertEquals(0, jdbcTemplate.queryForObject("SELECT count(*) FROM users", Integer.class));
        assertEquals(0, jdbcTemplate.queryForObject("SELECT count(*) FROM tenants", Integer.class));
        assertEquals(0, jdbcTemplate.queryForObject("SELECT count(*) FROM memberships", Integer.class));
        assertEquals(0, jdbcTemplate.queryForObject("SELECT count(*) FROM catalog_services", Integer.class));
        assertEquals(0, jdbcTemplate.queryForObject("SELECT count(*) FROM subscription_plans", Integer.class));
        assertEquals(0, jdbcTemplate.queryForObject("SELECT count(*) FROM tenant_subscriptions", Integer.class));
        assertEquals(0, jdbcTemplate.queryForObject("SELECT count(*) FROM tickets", Integer.class));
        assertEquals(0, jdbcTemplate.queryForObject("SELECT count(*) FROM ticket_comments", Integer.class));
        assertEquals(0, jdbcTemplate.queryForObject("SELECT count(*) FROM audit_events", Integer.class));
        assertEquals(0, jdbcTemplate.queryForObject("SELECT count(*) FROM notifications", Integer.class));
        assertEquals(
                255,
                jdbcTemplate.queryForObject(
                        """
                        SELECT character_maximum_length
                        FROM information_schema.columns
                        WHERE table_schema = current_schema()
                          AND table_name = 'users'
                          AND column_name = 'password_hash'
                        """,
                        Integer.class));
    }
}
