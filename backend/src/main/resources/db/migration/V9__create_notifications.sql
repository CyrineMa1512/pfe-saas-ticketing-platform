CREATE TABLE notifications (
    id UUID PRIMARY KEY,
    recipient_user_id UUID NOT NULL,
    tenant_id UUID NOT NULL,
    notification_type VARCHAR(32) NOT NULL,
    title VARCHAR(120) NOT NULL,
    message VARCHAR(240) NOT NULL,
    related_ticket_id UUID,
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_notifications_recipient_membership_tenant
        FOREIGN KEY (recipient_user_id, tenant_id)
        REFERENCES memberships (user_id, tenant_id) ON DELETE RESTRICT,
    CONSTRAINT fk_notifications_ticket_tenant
        FOREIGN KEY (related_ticket_id, tenant_id)
        REFERENCES tickets (id, tenant_id) ON DELETE RESTRICT,
    CONSTRAINT ck_notifications_type
        CHECK (notification_type IN ('TICKET_COMMENT', 'TICKET_ASSIGNED', 'TICKET_STATUS_CHANGED')),
    CONSTRAINT ck_notifications_title CHECK (length(btrim(title)) BETWEEN 1 AND 120),
    CONSTRAINT ck_notifications_message CHECK (length(btrim(message)) BETWEEN 1 AND 240)
);

CREATE INDEX ix_notifications_tenant_recipient_created_id
    ON notifications (tenant_id, recipient_user_id, created_at DESC, id DESC);

CREATE INDEX ix_notifications_tenant_recipient_unread_created
    ON notifications (tenant_id, recipient_user_id, created_at DESC)
    WHERE is_read = FALSE;

CREATE INDEX ix_notifications_related_ticket_tenant
    ON notifications (related_ticket_id, tenant_id)
    WHERE related_ticket_id IS NOT NULL;
