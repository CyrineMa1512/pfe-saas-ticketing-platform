<<<<<<< HEAD
# Ticketing SaaS foundation

A Java 21 / Spring Boot backend and React / TypeScript frontend for a multi-tenant ticket management platform. The backend includes identity and tenant persistence/services, global account registration and login, secure session logout, and platform Super Admin tenant management.

## Prerequisites

- Java 21
- Node.js and npm
- Docker Desktop (for the optional containerized PostgreSQL database)
- Git (recommended)

The Maven Wrapper (`backend/mvnw.cmd`) downloads and runs the pinned Maven version, so a separate Maven installation is not needed.

## Project layout

- `backend/` — Spring Boot REST application and modular monolith packages.
- `frontend/` — React and Vite application, split into `app`, `features`, and `shared`.
- `infra/` — local infrastructure configuration space.
- `docker-compose.yml` — local PostgreSQL service.

Backend modules are organized under `com.pfesaas.platform`: `identity`, `tenant`, `membership`, `catalog`, `subscription`, `ticket`, `audit`, and `notification`.

## Configure PostgreSQL

1. Copy `.env.example` to `.env`.
2. Set `DB_PASSWORD` in `.env` to a password you choose for local development. Do not commit `.env`.
3. Start the database from the project root:

   ```powershell
   docker compose up -d postgres
   ```

The Compose file publishes PostgreSQL on port `5433` (to avoid conflicting with a local PostgreSQL server on `5432`) and keeps its data in a named Docker volume.

For the Spring Boot application, provide these environment variables in the same terminal before starting it:

```powershell
$env:DB_URL = "jdbc:postgresql://localhost:5433/ticketing"
$env:DB_USERNAME = "ticketing_app"
$env:DB_PASSWORD = "your-local-password"
$env:SESSION_COOKIE_SECURE = "false"
```

Use the same password you chose in `.env`. The backend intentionally has no default database password.

## Run the backend

From `backend/`:

```powershell
.\mvnw.cmd spring-boot:run
```

The Spring Boot application starts at `http://localhost:8080`.
The session cookie defaults to `Secure`; set `SESSION_COOKIE_SECURE=false` only for local HTTP development. Keep the default (or set it explicitly to `true`) when serving the application over HTTPS.

OpenAPI documentation is available without signing in at `http://localhost:8080/swagger-ui.html`; the machine-readable specification is at `http://localhost:8080/v3/api-docs`. Swagger operations are grouped by module, and request DTOs, response DTOs, pagination parameters, and common problem responses are generated from the existing API contracts. API operations themselves remain authenticated. The documentation contains no credentials.

The public authentication endpoints are:

- `POST /api/v1/auth/register` — creates a global account without a tenant or membership.
- `POST /api/v1/auth/login` — authenticates and creates a server-side session.
- `POST /api/v1/auth/logout` — requires authentication and a valid CSRF token, invalidates the server-side session, and clears the session cookie.
- `GET /api/v1/auth/csrf` — bootstraps the CSRF cookie required for state-changing requests.

The React app should call the CSRF endpoint first with `credentials: "include"`, then send the readable `XSRF-TOKEN` cookie value in the `X-XSRF-TOKEN` header for registration, login, and logout. The session cookie is HttpOnly; do not copy it or any authentication secret into localStorage. Sessions expire after 30 minutes of inactivity by default (`SESSION_TIMEOUT`) and have a 12-hour absolute maximum age (`SESSION_MAX_AGE`). Expired JDBC sessions are cleaned up every minute by default (`SESSION_CLEANUP_CRON`). Account disablement and auth-version changes revoke all indexed sessions, while authenticated requests also validate the current account status and auth version. Credentialed CORS is restricted to `http://localhost:5173`. For HTTPS deployment set `SESSION_COOKIE_SECURE=true`; local HTTP development keeps it false.

## Platform tenant management

The following authenticated endpoints are restricted to active accounts assigned the platform-level `SUPER_ADMIN` role. The role is checked against PostgreSQL for each request; tenant membership roles do not grant platform access. Authenticated state-changing requests require the existing CSRF cookie and `X-XSRF-TOKEN` header. Anonymous requests are rejected as `401` before any handler can change tenant state.

- `POST /api/v1/platform/tenants` — creates an ACTIVE tenant without creating a membership. Request: `{"name":"Acme Support"}`. Returns `201` and the tenant ID, name, status, and timestamps.
- `GET /api/v1/platform/tenants` — lists tenants using only those same safe fields.
- `PATCH /api/v1/platform/tenants/{tenantId}/suspend` — suspends a tenant and returns its updated representation.
- `PATCH /api/v1/platform/tenants/{tenantId}/reactivate` — reactivates a tenant and returns its updated representation.

Unauthorized requests receive `401`, authenticated users without the platform role receive `403`, invalid names receive `400`, and missing tenant IDs receive `404`. The platform routes do not establish tenant context or grant Super Admin access to tenant ticket content.

## Service catalog and subscription plans

These platform management endpoints require an authenticated active account with the platform-level `SUPER_ADMIN` role. The role is checked against PostgreSQL; tenant roles do not grant access. State-changing requests require CSRF protection. Catalog services and plans are deactivated rather than deleted, and each plan may reference only active catalog services.

- `POST /api/v1/platform/catalog/services` — create a service. Example: `{"name":"Priority Support","description":"Priority technical support"}`.
- `GET /api/v1/platform/catalog/services` — list services, including their status.
- `PUT /api/v1/platform/catalog/services/{serviceId}` — update the service name and description.
- `PATCH /api/v1/platform/catalog/services/{serviceId}/activate`
- `PATCH /api/v1/platform/catalog/services/{serviceId}/deactivate`
- `POST /api/v1/platform/subscription-plans` — create a plan. Example:

  ```json
  {
    "name": "Business",
    "description": "Business support plan",
    "price": 49.99,
    "currency": "EUR",
    "billingInterval": "MONTHLY",
    "maxOpenTickets": 500,
    "maxActiveMembers": 25,
    "serviceIds": ["<active-catalog-service-uuid>"]
  }
  ```

- `GET /api/v1/platform/subscription-plans` — list plans.
- `GET /api/v1/platform/subscription-plans/{planId}` — view a plan and its associated service IDs.
- `PUT /api/v1/platform/subscription-plans/{planId}` — update plan information and service associations.
- `PATCH /api/v1/platform/subscription-plans/{planId}/activate`
- `PATCH /api/v1/platform/subscription-plans/{planId}/deactivate`

Prices are nonnegative decimal amounts with at most two fractional digits and an ISO 4217 currency code per plan. Ticket and member quotas must be nonnegative. These endpoints define the catalog only; they do not assign plans to tenants, process payments, or enforce quotas.

## Tenant subscriptions

Platform Super Admins can manage a tenant's subscription history. Tenant Admins can read the current subscription and history for their own tenant; tenant-side writes are not available.

- `POST /api/v1/platform/tenants/{tenantId}/subscriptions` — assign an active plan. Example: `{"planId":"<plan-uuid>","startAt":"2026-01-01T00:00:00Z","endAt":null}`.
- `GET /api/v1/platform/tenants/{tenantId}/subscriptions` — view current subscription and history.
- `PATCH /api/v1/platform/tenants/{tenantId}/subscriptions/{subscriptionId}/cancel` — cancel the active subscription and record its end time.
- `PATCH /api/v1/platform/tenants/{tenantId}/subscriptions/{subscriptionId}/change-plan` — replace the active subscription while preserving its history. Example: `{"planId":"<new-active-plan-uuid>"}`.
- `GET /api/v1/tenants/{tenantId}/subscription` — Tenant Admin read-only view of that tenant's current subscription and history.

Subscription records are retained; changing plans cancels the previous active row and creates a new row starting at the change time. Active subscriptions start immediately or in the past, not at a future time; a supplied end time must follow both the start time and current time. Only one active subscription per tenant is allowed, enforced by both tenant-row locking and a PostgreSQL partial unique index. Suspended tenants retain read-only access under the existing tenant suspension policy. This step does not process payments, automatically expire subscriptions, or enforce plan quotas.

## Tenant request isolation

Tenant-scoped API routes use `/api/v1/tenants/{tenantId}/...`; endpoints that use another route may select the tenant with `X-Tenant-ID`. Either value is only a selector: the tenant security filter derives the user ID from the authenticated principal and verifies the user's current active membership and role in PostgreSQL before setting a request-local tenant context. A missing, suspended, or cross-tenant membership receives a generic `404`. The context is cleared in a `finally` block after every request.

Tenant roles are not stored in the session. Use `TenantAuthorizationService` to require the current tenant role. Tenant-scoped repository queries must include the established `tenantId` as well as the resource ID; return the same not-found response for absent and cross-tenant resources. Platform Super Admin authorization is separate and does not establish tenant membership or tenant context. A suspended tenant permits only `GET`, `HEAD`, and `OPTIONS`; the filter rejects writes, and tenant write services should also call `requireTenantWritable()` inside their transaction. Tenant subscription management and core ticket management are implemented; invitations and other tenant-scoped flows remain future work.

## Tenant membership management

Membership routes use `/api/v1/tenants/{tenantId}/members`. The tenant ID is only a selector: the tenant filter establishes context from the authenticated user's current membership, and each management operation requires an active `TENANT_ADMIN` membership in that tenant. Super Admin does not bypass this check.

- `GET /api/v1/tenants/{tenantId}/members?page=0&size=25` — paginated member list; page size is limited to 100.
- `POST /api/v1/tenants/{tenantId}/members` — adds an existing user. Example: `{"userId":"<global-user-uuid>","role":"AGENT_SUPPORT"}`.
- `PATCH /api/v1/tenants/{tenantId}/members/{membershipId}/role` — changes role. Example: `{"role":"USER"}`.
- `PATCH /api/v1/tenants/{tenantId}/members/{membershipId}/suspend`
- `PATCH /api/v1/tenants/{tenantId}/members/{membershipId}/reactivate`

List and mutation responses expose membership ID, user ID, email, display name, role, status, and membership timestamps only. `LEFT` memberships are not reactivated or altered through these endpoints; an existing membership in any status prevents duplicate creation. Membership writes require CSRF and are rejected while the tenant is suspended. Tenant-row locking serializes membership additions and changes, including last-active-admin checks.

Active-member quota enforcement uses the tenant's current ACTIVE subscription and plan from PostgreSQL. Only ACTIVE memberships count; suspended and LEFT memberships do not. New memberships and reactivations are rejected when the quota is full, while role changes do not consume additional capacity. The quota lookup and membership write run in the same transaction under the tenant-row lock. A missing, expired, or inactive-plan subscription blocks quota-consuming membership operations.

`OpenTicketQuotaService` is backed by the ticket module's PostgreSQL count provider, which counts only `OPEN` and `IN_PROGRESS` tickets for the requested tenant. Future ticket write paths must still enforce the authenticated tenant context and call `requireTenantWritable()`; the quota service is not an authorization check. Keep the quota check and ticket write in one transaction. The tenant-row lock serializes concurrent capacity-consuming writes, and the service fails closed if no count provider is configured.

## Ticket management and collaboration

Ticket routes are tenant-scoped at `/api/v1/tenants/{tenantId}/tickets`. The tenant ID in the path is only a selector and is verified against the authenticated membership context. `USER` members can create and read only their own tickets; `AGENT_SUPPORT` and `TENANT_ADMIN` can read all tickets in their tenant and manage lifecycle status. Platform `SUPER_ADMIN` does not get ticket access. Suspended tenants allow authorized reads but reject writes.

- `POST /api/v1/tenants/{tenantId}/tickets` — a `USER` creates a ticket with `title`, `description`, `category`, and `priority` (`LOW`, `MEDIUM`, `HIGH`, `URGENT`). The creator membership is resolved from current database-backed tenant context.
- `GET /api/v1/tenants/{tenantId}/tickets?page=0&size=20` — bounded paginated list, optionally filtered by `status`, `priority`, `category`, `assignedAgentMembershipId`, and a title/description `search`; `sortBy` accepts `createdAt`, `priority`, or `updatedAt`, and `direction` accepts `asc` or `desc`. Page size is capped at 100.
- `GET /api/v1/tenants/{tenantId}/tickets/{ticketId}` — fetch a ticket subject to tenant and creator scope.
- `PATCH /api/v1/tenants/{tenantId}/tickets/{ticketId}/status` — request example: `{"status":"RESOLVED"}`.
- `PATCH /api/v1/tenants/{tenantId}/tickets/{ticketId}` — controlled edits. Users may change all editable details on their own `OPEN` tickets; agents and tenant admins may change only category and priority.
- `PATCH /api/v1/tenants/{tenantId}/tickets/{ticketId}/assignment` — tenant admins assign, reassign, or unassign by sending `{"assignedMembershipId":"<active-agent-membership-uuid>"}` or `{"assignedMembershipId":null}`.
- `PATCH /api/v1/tenants/{tenantId}/tickets/{ticketId}/claim` and `/release` — agents claim an unassigned ticket or release their own assignment.
- `POST /api/v1/tenants/{tenantId}/tickets/{ticketId}/comments` — request example: `{"content":"I can reproduce this issue.","visibility":"PUBLIC"}`. Agents and tenant admins may also create `INTERNAL` comments.
- `GET /api/v1/tenants/{tenantId}/tickets/{ticketId}/comments?page=0&size=20` — paginated comments. Users see only public comments on their own tickets; agents and tenant admins see both visibilities.

Allowed transitions are `OPEN → IN_PROGRESS`, `OPEN → RESOLVED`, `IN_PROGRESS → OPEN`, `IN_PROGRESS → RESOLVED`, `RESOLVED → OPEN`, and `RESOLVED → CLOSED`. Closed tickets are final. Resolving and closing stop tickets from consuming open-ticket quota. Creation and reopening run the PostgreSQL-backed `OpenTicketCountProvider` count and ticket write in one transaction. Tenant-row locking serializes creation, reopening, and status writes so concurrent requests cannot exceed the plan quota. V6 adds tenant-scoped indexes and a composite creator-membership/tenant foreign key.

Ticket assignment and comment writes lock the tenant row before locking the ticket, preserving the existing serialization strategy and preventing cross-tenant assignment races. Assignment targets are rechecked in PostgreSQL for active `AGENT_SUPPORT` membership; the API does not accept a client-supplied actor or tenant ID in the request body. V7 adds tenant-consistent foreign keys for assignees, comment authors, and comment tickets. Ticket responses include safe creator and assigned-agent summaries, a role-visible comment count, and last activity time. Internal comment text, counts, and activity timestamps are not exposed to regular users.

Closed tickets cannot be edited, assigned, claimed, released, or commented on. Comment edit/delete endpoints are not included in this step.

## Audit logs and dashboards

Important tenant and platform mutations write audit events in the same database transaction as the business change. Events include membership changes, ticket lifecycle/edit/assignment changes, tenant status changes, and subscription creation/cancellation/plan changes. Metadata is limited to safe identifiers and state/field names; passwords, session/CSRF/invitation/reset tokens, ticket descriptions, and comment text are not recorded.

- `GET /api/v1/tenants/{tenantId}/audit-logs?page=0&size=25` — Tenant Admins can view tenant history; Agent Support sees ticket-related events only. Regular Users and platform Super Admins cannot use this tenant endpoint. Page size is capped at 100.
- `GET /api/v1/platform/audit-logs?page=0&size=25` — Super Admin-only administrative events; platform history excludes ticket events and content. Page size is capped at 100.
- `GET /api/v1/tenants/{tenantId}/dashboard` — returns role-specific statistics for Tenant Admin, Agent Support, or User. Admin data includes active-member and ticket status/priority counts, open-ticket quota and valid active plan information, and recent tenant activity. Agent data includes assigned/unassigned ticket counts, status counts, and recent ticket activity. User data is restricted to their own ticket counts and recently updated tickets.
- `GET /api/v1/platform/dashboard` — Super Admin-only tenant, subscription, and registered-user totals. It contains no ticket content or ticket details.

Audit events are persisted by V8 and protected by tenant scope and actor/entity foreign keys. Dashboard counts use database aggregation queries, return zero-valued groups for empty data, and expose lightweight DTOs rather than persistence entities.

## In-app notifications

Notifications are created transactionally for new PUBLIC ticket comments, ticket assignments to another user, and ticket status changes. They use generic server-authored text and never copy ticket titles, descriptions, or comment content. INTERNAL comments do not generate notifications; actors are not notified about their own activity; assigning a ticket to its current agent does not create a duplicate notification.

- `GET /api/v1/tenants/{tenantId}/notifications?page=0&size=20` — newest-first notifications for the authenticated active member only; page size is capped at 100.
- `GET /api/v1/tenants/{tenantId}/notifications/unread-count` — unread count for the authenticated user in the current tenant.
- `PATCH /api/v1/tenants/{tenantId}/notifications/{notificationId}/read` — mark that user's notification as read.
- `PATCH /api/v1/tenants/{tenantId}/notifications/read-all` — mark all that user's notifications in the tenant as read.

Notification lookups include both tenant and recipient IDs. Other users' and cross-tenant notification IDs return a generic `404`. The existing tenant context denies Super Admin access and rejects writes while a tenant is suspended. V9 adds the notification table, membership/ticket tenant-consistency foreign keys, and recipient/unread indexes.

To run backend tests and package the application:

```powershell
.\mvnw.cmd test
.\mvnw.cmd package
```

PostgreSQL integration tests are enabled by setting `$env:RUN_DATABASE_MIGRATION_TESTS = "true"` before running Maven. Use a disposable test database for integration and migration tests; the migration integration test asserts that migrations themselves do not create account or tenant rows.

## Run the frontend

In a separate terminal, from `frontend/`:

```powershell
npm install
npm run dev
```

Vite prints the local development URL (normally `http://localhost:5173`). To create a production build, run `npm run build`.

## Database migrations

Flyway scans `backend/src/main/resources/db/migration` for versioned SQL migrations. V1 creates identity and tenant tables, V2 creates Spring Session JDBC tables, V3 widens the user password-hash column, V4 creates service catalog and subscription plan tables, V5 creates tenant subscription history, V6 creates tenant-scoped ticket persistence, V7 adds ticket assignments/comments and collaboration indexes, V8 creates tenant-scoped audit-event persistence and its query indexes, and V9 creates in-app notification persistence and indexes. Spring Session schema auto-initialization is disabled so Flyway remains the sole schema manager. See the migration directory README before adding future migrations.
=======
# pfe-saas-ticketing-platform
Multi-tenant SaaS support ticketing platform built with Spring Boot and React.
>>>>>>> 1df335efd5d0d45a847b9b6f9b3b734a0be2ba7f
