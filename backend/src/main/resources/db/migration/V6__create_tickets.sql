ALTER TABLE memberships
    ADD CONSTRAINT uk_memberships_id_tenant UNIQUE (id, tenant_id);

CREATE TABLE tickets (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    creator_membership_id UUID NOT NULL,
    title VARCHAR(200) NOT NULL,
    description TEXT NOT NULL,
    category VARCHAR(100) NOT NULL,
    priority VARCHAR(16) NOT NULL,
    status VARCHAR(16) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    resolved_at TIMESTAMPTZ,
    closed_at TIMESTAMPTZ,
    CONSTRAINT fk_tickets_tenant FOREIGN KEY (tenant_id)
        REFERENCES tenants (id) ON DELETE RESTRICT,
    CONSTRAINT fk_tickets_creator_membership_tenant FOREIGN KEY (creator_membership_id, tenant_id)
        REFERENCES memberships (id, tenant_id) ON DELETE RESTRICT,
    CONSTRAINT ck_tickets_title CHECK (
        length(btrim(title)) BETWEEN 1 AND 200
    ),
    CONSTRAINT ck_tickets_description CHECK (
        length(btrim(description)) BETWEEN 1 AND 10000
    ),
    CONSTRAINT ck_tickets_category CHECK (
        length(btrim(category)) BETWEEN 1 AND 100
    ),
    CONSTRAINT ck_tickets_priority CHECK (
        priority IN ('LOW', 'MEDIUM', 'HIGH', 'URGENT')
    ),
    CONSTRAINT ck_tickets_status CHECK (
        status IN ('OPEN', 'IN_PROGRESS', 'RESOLVED', 'CLOSED')
    ),
    CONSTRAINT ck_tickets_timestamps CHECK (
        updated_at >= created_at
        AND (resolved_at IS NULL OR resolved_at >= created_at)
        AND (closed_at IS NULL OR closed_at >= created_at)
        AND (resolved_at IS NULL OR updated_at >= resolved_at)
        AND (closed_at IS NULL OR updated_at >= closed_at)
        AND (closed_at IS NULL OR resolved_at IS NOT NULL AND closed_at >= resolved_at)
    ),
    CONSTRAINT ck_tickets_lifecycle_timestamps CHECK (
        (status IN ('OPEN', 'IN_PROGRESS') AND resolved_at IS NULL AND closed_at IS NULL)
        OR (status = 'RESOLVED' AND resolved_at IS NOT NULL AND closed_at IS NULL)
        OR (status = 'CLOSED' AND resolved_at IS NOT NULL AND closed_at IS NOT NULL)
    )
);

CREATE INDEX ix_tickets_tenant_created_id
    ON tickets (tenant_id, created_at DESC, id DESC);

CREATE INDEX ix_tickets_tenant_status_created_id
    ON tickets (tenant_id, status, created_at DESC, id DESC);

CREATE INDEX ix_tickets_tenant_priority_created_id
    ON tickets (tenant_id, priority, created_at DESC, id DESC);

CREATE INDEX ix_tickets_tenant_category_created_id
    ON tickets (tenant_id, category, created_at DESC, id DESC);

CREATE INDEX ix_tickets_tenant_creator_created_id
    ON tickets (tenant_id, creator_membership_id, created_at DESC, id DESC);
