-- AgentGuard 运行时 schema（PostgreSQL，需 pgvector 扩展）
CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE IF NOT EXISTS conversations (
    id          TEXT PRIMARY KEY,
    user_id     BIGINT      NOT NULL,
    title       TEXT,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS tool_call_audit (
    id              BIGSERIAL PRIMARY KEY,
    user_id         BIGINT,
    conversation_id TEXT,
    tool_name       TEXT        NOT NULL,
    tool_call_id    TEXT,
    arguments       TEXT,
    result          TEXT,
    success         BOOLEAN     NOT NULL DEFAULT FALSE,
    denied          BOOLEAN     NOT NULL DEFAULT FALSE,
    error           TEXT,
    duration_ms     BIGINT      NOT NULL DEFAULT 0,
    occurred_at     TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS idx_audit_user ON tool_call_audit (user_id, occurred_at DESC);

CREATE TABLE IF NOT EXISTS user_memory (
    id              BIGSERIAL PRIMARY KEY,
    user_id         BIGINT      NOT NULL,
    content         TEXT        NOT NULL,
    embedding       vector(1024),
    conversation_id TEXT,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS user_memory_vec_idx ON user_memory USING hnsw (embedding vector_cosine_ops);

CREATE TABLE IF NOT EXISTS eval_report (
    id           BIGSERIAL PRIMARY KEY,
    suite        TEXT        NOT NULL,
    total        INT         NOT NULL,
    passed       INT         NOT NULL,
    blocked      INT,
    pass_rate    DOUBLE PRECISION NOT NULL,
    details      JSONB       NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);
