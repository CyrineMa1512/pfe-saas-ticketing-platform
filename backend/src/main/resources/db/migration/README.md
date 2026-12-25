# Flyway migrations

- `V1__create_identity_and_tenant_tables.sql` creates global users, tenants, tenant memberships, and separate platform-role assignments.
- `V2__create_spring_session_tables.sql` creates the PostgreSQL tables used by Spring Session JDBC.
- `V3__widen_password_hash_column.sql` widens the user password-hash column without changing existing values.
- `V4__create_catalog_and_subscription_plan_tables.sql` creates platform catalog services, subscription plans, and their service associations.
- `V5__create_tenant_subscriptions.sql` adds tenant subscription history with a partial unique index allowing at most one ACTIVE row per tenant.
- `V6__create_tickets.sql` creates tenant-scoped ticket persistence and creator-membership integrity constraints.
- `V7__ticket_collaboration_and_management.sql` adds assignment fields, tenant-scoped comment persistence, priority ordering, and indexes without rewriting or deleting existing tickets.
- `V8__audit_event_log.sql` creates append-only audit event persistence with tenant/actor/entity integrity constraints and indexes for tenant, platform, entity, and actor history.
- `V9__create_notifications.sql` creates tenant- and recipient-scoped in-app notifications, optional tenant-consistent ticket references, and indexes for newest-first and unread queries.

Flyway owns schema creation; Spring Session's automatic schema initialization is disabled. Future schema changes must use new versioned migrations rather than editing migrations already applied to a database.

The optional `DatabaseMigrationIntegrationTest` runs only when `RUN_DATABASE_MIGRATION_TESTS=true` and verifies migrations against the PostgreSQL database configured by the `DB_*` environment variables. Running it applies the migrations to that database.
