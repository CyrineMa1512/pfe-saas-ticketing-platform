CREATE TABLE audit_events (
    id UUID PRIMARY KEY,
    actor_user_id UUID NOT NULL,
    tenant_id UUID,
    action_type VARCHAR(64) NOT NULL,
    entity_type VARCHAR(32) NOT NULL,
    entity_id UUID NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL,
    platform_action BOOLEAN NOT NULL DEFAULT FALSE,
    metadata JSONB NOT NULL DEFAULT '{}'::jsonb,
    CONSTRAINT fk_audit_events_actor FOREIGN KEY (actor_user_id)
        REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_audit_events_tenant FOREIGN KEY (tenant_id)
        REFERENCES tenants (id) ON DELETE RESTRICT,
    CONSTRAINT ck_audit_events_action CHECK (
        action_type IN (
            'TENANT_CREATED',
            'TENANT_SUSPENDED',
            'TENANT_REACTIVATED',
            'TENANT_MEMBER_ADDED',
            'MEMBERSHIP_ROLE_CHANGED',
            'MEMBER_SUSPENDED',
            'MEMBER_REACTIVATED',
            'SUBSCRIPTION_CREATED',
            'SUBSCRIPTION_CANCELLED',
            'SUBSCRIPTION_PLAN_CHANGED',
            'TICKET_CREATED',
            'TICKET_EDITED',
            'TICKET_STATUS_CHANGED',
            'TICKET_RESOLVED',
            'TICKET_CLOSED',
            'TICKET_ASSIGNED',
            'TICKET_REASSIGNED',
            'TICKET_UNASSIGNED',
            'TICKET_CLAIMED',
            'TICKET_RELEASED'
        )
    ),
    CONSTRAINT ck_audit_events_entity_type CHECK (
        entity_type IN ('TENANT', 'MEMBERSHIP', 'SUBSCRIPTION', 'TICKET')
    ),
    CONSTRAINT ck_audit_events_metadata_object CHECK (jsonb_typeof(metadata) = 'object')
);

CREATE INDEX ix_audit_events_tenant_occurred_id
    ON audit_events (tenant_id, occurred_at DESC, id DESC);

CREATE INDEX ix_audit_events_tenant_entity_occurred_id
    ON audit_events (tenant_id, entity_type, occurred_at DESC, id DESC);

CREATE INDEX ix_audit_events_platform_occurred_id
    ON audit_events (platform_action, occurred_at DESC, id DESC)
    WHERE platform_action = TRUE;

CREATE INDEX ix_audit_events_actor_occurred
    ON audit_events (actor_user_id, occurred_at DESC);
