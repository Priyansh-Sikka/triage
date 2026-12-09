-- Triage pipeline schema.
-- Three stages persisted: raw ingestion -> structured analysis -> triggered action.

CREATE TABLE ingestion (
    id            UUID         PRIMARY KEY,
    tenant_id     VARCHAR(128) NOT NULL,
    source        VARCHAR(64),
    raw_content   TEXT         NOT NULL,
    content_hash  VARCHAR(64)  NOT NULL,
    status        VARCHAR(24)  NOT NULL DEFAULT 'RECEIVED',
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX idx_ingestion_tenant_created ON ingestion (tenant_id, created_at DESC);
CREATE INDEX idx_ingestion_status         ON ingestion (status);
CREATE INDEX idx_ingestion_content_hash   ON ingestion (content_hash);

CREATE TABLE analysis (
    id             UUID        PRIMARY KEY,
    ingestion_id   UUID        NOT NULL REFERENCES ingestion (id) ON DELETE CASCADE,
    urgency_score  SMALLINT    NOT NULL CHECK (urgency_score BETWEEN 1 AND 10),
    category       VARCHAR(48) NOT NULL,
    summary        TEXT        NOT NULL,
    model          VARCHAR(64) NOT NULL,
    from_cache     BOOLEAN     NOT NULL DEFAULT FALSE,
    latency_ms     INTEGER,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX uq_analysis_ingestion ON analysis (ingestion_id);
CREATE INDEX idx_analysis_category        ON analysis (category);
CREATE INDEX idx_analysis_urgency         ON analysis (urgency_score DESC);

CREATE TABLE action_execution (
    id           UUID         PRIMARY KEY,
    analysis_id  UUID         NOT NULL REFERENCES analysis (id) ON DELETE CASCADE,
    type         VARCHAR(24)  NOT NULL,           -- WEBHOOK | EMAIL
    target       VARCHAR(512) NOT NULL,
    status       VARCHAR(24)  NOT NULL DEFAULT 'PENDING',
    detail       TEXT,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX idx_action_analysis ON action_execution (analysis_id);
CREATE INDEX idx_action_status   ON action_execution (status);
