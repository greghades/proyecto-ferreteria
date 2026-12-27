-- =============================================================================
-- Inicialización idempotente de ferreteria_ai en Neon PostgreSQL (pgvector)
-- Ejecutar conectado a la base de datos: ferreteria_ai
-- (En Neon SQL Editor, selecciona "ferreteria_ai" antes de ejecutar este script)
-- Compatible con Google Gemini text-embedding-004 (768 dimensiones).
-- =============================================================================

-- 1. Extensión vectorial pgvector
CREATE EXTENSION IF NOT EXISTS vector;

-- 2. Tabla de documentos RAG (conocimiento del negocio y catálogo)
CREATE TABLE IF NOT EXISTS rag_documents (
    id BIGSERIAL PRIMARY KEY,
    source_key VARCHAR(150) NOT NULL,
    chunk_index INTEGER NOT NULL DEFAULT 0,
    content TEXT NOT NULL,
    metadata JSONB NOT NULL DEFAULT '{}'::jsonb,
    embedding vector(768) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (source_key, chunk_index)
);

CREATE INDEX IF NOT EXISTS idx_rag_documents_embedding_hnsw
    ON rag_documents USING hnsw (embedding vector_cosine_ops);

CREATE INDEX IF NOT EXISTS idx_rag_documents_metadata_gin
    ON rag_documents USING gin (metadata);

-- 3. Tablas base de trazabilidad conversacional (WhatsApp / Admin Chat)
CREATE TABLE IF NOT EXISTS ai_conversations (
    id BIGSERIAL PRIMARY KEY,
    channel VARCHAR(30) NOT NULL CHECK (channel IN ('WHATSAPP', 'ADMIN_CHAT')),
    external_contact_id VARCHAR(120) NOT NULL,
    contact_name VARCHAR(160),
    status VARCHAR(30) NOT NULL DEFAULT 'BOT_ACTIVE'
        CHECK (status IN ('BOT_ACTIVE', 'NEEDS_HUMAN', 'HUMAN_HANDLING', 'CLOSED')),
    last_message_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (channel, external_contact_id)
);

CREATE INDEX IF NOT EXISTS idx_ai_conversations_status_last_msg
    ON ai_conversations (status, last_message_at DESC);

CREATE TABLE IF NOT EXISTS ai_messages (
    id BIGSERIAL PRIMARY KEY,
    conversation_id BIGINT NOT NULL REFERENCES ai_conversations(id) ON DELETE CASCADE,
    sender_role VARCHAR(20) NOT NULL CHECK (sender_role IN ('USER', 'ASSISTANT', 'ADMIN', 'SYSTEM')),
    body TEXT NOT NULL,
    metadata JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_ai_messages_conversation_created
    ON ai_messages (conversation_id, created_at ASC);
