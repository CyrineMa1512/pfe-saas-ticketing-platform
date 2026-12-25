CREATE TABLE tenant_subscriptions (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    plan_id UUID NOT NULL,
    status VARCHAR(16) NOT NULL,
    start_at TIMESTAMPTZ NOT NULL,
    end_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_tenant_subscriptions_tenant FOREIGN KEY (tenant_id)
        REFERENCES tenants (id) ON DELETE RESTRICT,
    CONSTRAINT fk_tenant_subscriptions_plan FOREIGN KEY (plan_id)
        REFERENCES subscription_plans (id) ON DELETE RESTRICT,
    CONSTRAINT ck_tenant_subscriptions_status CHECK (status IN ('ACTIVE', 'CANCELLED', 'EXPIRED')),
    CONSTRAINT ck_tenant_subscriptions_period CHECK (end_at IS NULL OR end_at > start_at),
    CONSTRAINT ck_tenant_subscriptions_timestamps CHECK (updated_at >= created_at)
);

CREATE UNIQUE INDEX uq_tenant_subscriptions_one_active_per_tenant
    ON tenant_subscriptions (tenant_id)
    WHERE status = 'ACTIVE';

CREATE INDEX ix_tenant_subscriptions_history
    ON tenant_subscriptions (tenant_id, created_at, id);

CREATE INDEX ix_tenant_subscriptions_plan
    ON tenant_subscriptions (plan_id);
