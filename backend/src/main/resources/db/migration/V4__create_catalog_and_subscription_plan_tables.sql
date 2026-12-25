CREATE TABLE catalog_services (
    id UUID PRIMARY KEY,
    name VARCHAR(120) NOT NULL,
    description VARCHAR(2000) NOT NULL,
    status VARCHAR(16) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_catalog_services_name CHECK (length(btrim(name)) > 0),
    CONSTRAINT ck_catalog_services_description CHECK (length(btrim(description)) > 0),
    CONSTRAINT ck_catalog_services_status CHECK (status IN ('ACTIVE', 'INACTIVE')),
    CONSTRAINT ck_catalog_services_timestamps CHECK (updated_at >= created_at)
);

CREATE TABLE subscription_plans (
    id UUID PRIMARY KEY,
    name VARCHAR(120) NOT NULL,
    description VARCHAR(2000) NOT NULL,
    price NUMERIC(12, 2) NOT NULL,
    currency VARCHAR(3) NOT NULL,
    billing_interval VARCHAR(16) NOT NULL,
    max_open_tickets INTEGER NOT NULL,
    max_active_members INTEGER NOT NULL,
    status VARCHAR(16) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_subscription_plans_name CHECK (length(btrim(name)) > 0),
    CONSTRAINT ck_subscription_plans_description CHECK (length(btrim(description)) > 0),
    CONSTRAINT ck_subscription_plans_price CHECK (price >= 0),
    CONSTRAINT ck_subscription_plans_currency CHECK (currency ~ '^[A-Z]{3}$'),
    CONSTRAINT ck_subscription_plans_billing_interval CHECK (billing_interval IN ('MONTHLY', 'YEARLY')),
    CONSTRAINT ck_subscription_plans_max_open_tickets CHECK (max_open_tickets >= 0),
    CONSTRAINT ck_subscription_plans_max_active_members CHECK (max_active_members >= 0),
    CONSTRAINT ck_subscription_plans_status CHECK (status IN ('ACTIVE', 'INACTIVE')),
    CONSTRAINT ck_subscription_plans_timestamps CHECK (updated_at >= created_at)
);

CREATE TABLE subscription_plan_services (
    plan_id UUID NOT NULL,
    service_id UUID NOT NULL,
    CONSTRAINT pk_subscription_plan_services PRIMARY KEY (plan_id, service_id),
    CONSTRAINT fk_subscription_plan_services_plan FOREIGN KEY (plan_id)
        REFERENCES subscription_plans (id) ON DELETE RESTRICT,
    CONSTRAINT fk_subscription_plan_services_service FOREIGN KEY (service_id)
        REFERENCES catalog_services (id) ON DELETE RESTRICT
);

CREATE INDEX ix_subscription_plans_status_created_at
    ON subscription_plans (status, created_at, id);
