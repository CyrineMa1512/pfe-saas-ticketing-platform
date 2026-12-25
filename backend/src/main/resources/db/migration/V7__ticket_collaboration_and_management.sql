ALTER TABLE tickets
    ADD COLUMN assigned_membership_id UUID,
    ADD COLUMN assigned_at TIMESTAMPTZ,
    ADD COLUMN priority_sort_order SMALLINT GENERATED ALWAYS AS (
        CASE priority
            WHEN 'LOW' THEN 1
            WHEN 'MEDIUM' THEN 2
            WHEN 'HIGH' THEN 3
            WHEN 'URGENT' THEN 4
        END
    ) STORED,
    ADD CONSTRAINT uq_tickets_id_tenant UNIQUE (id, tenant_id),
    ADD CONSTRAINT fk_tickets_assigned_membership_tenant
        FOREIGN KEY (assigned_membership_id, tenant_id)
        REFERENCES memberships (id, tenant_id) ON DELETE RESTRICT,
    ADD CONSTRAINT ck_tickets_assignment CHECK (
        (assigned_membership_id IS NULL AND assigned_at IS NULL)
        OR (assigned_membership_id IS NOT NULL AND assigned_at IS NOT NULL)
    ),
    ADD CONSTRAINT ck_tickets_assignment_timestamps CHECK (
        assigned_at IS NULL OR assigned_at >= created_at AND assigned_at <= updated_at
    );

CREATE INDEX ix_tickets_tenant_assignee_created_id
    ON tickets (tenant_id, assigned_membership_id, created_at DESC, id DESC);

CREATE INDEX ix_tickets_tenant_priority_order_id
    ON tickets (tenant_id, priority_sort_order, id);

CREATE TABLE ticket_comments (
    id UUID PRIMARY KEY,
    ticket_id UUID NOT NULL,
    tenant_id UUID NOT NULL,
    author_membership_id UUID NOT NULL,
    content VARCHAR(5000) NOT NULL,
    visibility VARCHAR(16) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_ticket_comments_ticket_tenant FOREIGN KEY (ticket_id, tenant_id)
        REFERENCES tickets (id, tenant_id) ON DELETE RESTRICT,
    CONSTRAINT fk_ticket_comments_author_tenant FOREIGN KEY (author_membership_id, tenant_id)
        REFERENCES memberships (id, tenant_id) ON DELETE RESTRICT,
    CONSTRAINT ck_ticket_comments_content CHECK (
        length(btrim(content)) BETWEEN 1 AND 5000
    ),
    CONSTRAINT ck_ticket_comments_visibility CHECK (
        visibility IN ('PUBLIC', 'INTERNAL')
    ),
    CONSTRAINT ck_ticket_comments_timestamps CHECK (
        updated_at >= created_at
    )
);

CREATE INDEX ix_ticket_comments_tenant_ticket_created_id
    ON ticket_comments (tenant_id, ticket_id, created_at DESC, id DESC);

CREATE INDEX ix_ticket_comments_tenant_ticket_visibility_created_id
    ON ticket_comments (tenant_id, ticket_id, visibility, created_at DESC, id DESC);

CREATE INDEX ix_ticket_comments_tenant_author_created
    ON ticket_comments (tenant_id, author_membership_id, created_at);
