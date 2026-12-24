-- =============================================================================
-- V9: Tablas para Monitor WhatsApp (escalamiento humano) y Notificaciones Admin
-- =============================================================================

CREATE TABLE whatsapp_conversations (
    id                   BIGSERIAL PRIMARY KEY,
    remote_jid           VARCHAR(120) NOT NULL UNIQUE,
    contact_name         VARCHAR(160),
    instance_name        VARCHAR(80)  NOT NULL DEFAULT 'ferreteria-wa',
    status               VARCHAR(30)  NOT NULL DEFAULT 'BOT_ACTIVE'
        CHECK (status IN ('BOT_ACTIVE', 'NEEDS_HUMAN', 'HUMAN_HANDLING', 'CLOSED')),
    last_message_preview TEXT,
    last_message_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at           TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at           TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_whatsapp_conversations_status_last_msg
    ON whatsapp_conversations (status, last_message_at DESC);

CREATE TABLE whatsapp_messages (
    id              BIGSERIAL PRIMARY KEY,
    conversation_id BIGINT       NOT NULL REFERENCES whatsapp_conversations(id) ON DELETE CASCADE,
    sender_role     VARCHAR(20)  NOT NULL CHECK (sender_role IN ('USER', 'ASSISTANT', 'ADMIN', 'SYSTEM')),
    body            TEXT         NOT NULL,
    external_id     VARCHAR(120),
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_whatsapp_messages_conversation_created
    ON whatsapp_messages (conversation_id, created_at ASC);

CREATE TABLE admin_notifications (
    id              BIGSERIAL PRIMARY KEY,
    type            VARCHAR(40)  NOT NULL CHECK (type IN ('LOW_STOCK', 'AR_DUE', 'AP_DUE', 'WHATSAPP_ESCALATION', 'SYSTEM')),
    severity        VARCHAR(20)  NOT NULL DEFAULT 'INFO' CHECK (severity IN ('INFO', 'WARNING', 'CRITICAL')),
    title           VARCHAR(180) NOT NULL,
    message         TEXT         NOT NULL,
    dedupe_key      VARCHAR(160),
    reference_id    BIGINT,
    is_read         BOOLEAN      NOT NULL DEFAULT FALSE,
    read_at         TIMESTAMP WITH TIME ZONE,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_admin_notifications_read_created
    ON admin_notifications (is_read, created_at DESC);

CREATE INDEX idx_admin_notifications_dedupe_read
    ON admin_notifications (dedupe_key, is_read);
