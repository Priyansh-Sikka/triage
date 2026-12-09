-- Stage 2: from a single-item pipeline to a multi-channel triage platform.
--
-- Adds the four things the pipeline could not do before:
--   * accept messages from named channels, without duplicating on redelivery
--   * group related messages into one incident
--   * hold every ticket to a response deadline, and escalate when it slips
--   * record a human's verdict next to the AI's, so accuracy is measurable

-- ---------------------------------------------------------------- renames --
-- "ingestion" was pipeline vocabulary; the domain object is a ticket.
ALTER TABLE ingestion RENAME TO ticket;
ALTER INDEX idx_ingestion_tenant_created RENAME TO idx_ticket_tenant_created;
ALTER INDEX idx_ingestion_status         RENAME TO idx_ticket_status;
ALTER INDEX idx_ingestion_content_hash   RENAME TO idx_ticket_content_hash;

ALTER TABLE analysis RENAME COLUMN ingestion_id TO ticket_id;
ALTER INDEX uq_analysis_ingestion RENAME TO uq_analysis_ticket;

-- ------------------------------------------------------------ new tables --

-- Support staff. Tickets are routed to an agent; escalations go to the LEAD.
CREATE TABLE agent (
    id          UUID         PRIMARY KEY,
    tenant_id   VARCHAR(128) NOT NULL,
    name        VARCHAR(128) NOT NULL,
    email       VARCHAR(255) NOT NULL,
    team        VARCHAR(64)  NOT NULL,
    role        VARCHAR(16)  NOT NULL DEFAULT 'AGENT',   -- AGENT | LEAD
    active      BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX uq_agent_tenant_email ON agent (tenant_id, email);
CREATE INDEX idx_agent_tenant_team ON agent (tenant_id, team, active);

-- A burst of related tickets ("payments failing") collapsed into one thing
-- a human is paged about once.
CREATE TABLE incident (
    id            UUID         PRIMARY KEY,
    tenant_id     VARCHAR(128) NOT NULL,
    title         VARCHAR(255) NOT NULL,
    category      VARCHAR(48)  NOT NULL,
    signature     TEXT         NOT NULL,      -- normalised keyword fingerprint
    status        VARCHAR(16)  NOT NULL DEFAULT 'OPEN',  -- OPEN | RESOLVED
    ticket_count  INTEGER      NOT NULL DEFAULT 0,
    max_priority  SMALLINT     NOT NULL DEFAULT 0,
    alerted       BOOLEAN      NOT NULL DEFAULT FALSE,
    opened_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    last_seen_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    resolved_at   TIMESTAMPTZ
);

CREATE INDEX idx_incident_open ON incident (tenant_id, status, last_seen_at DESC);

-- How fast each priority band must get a first response.
CREATE TABLE sla_policy (
    id                      UUID         PRIMARY KEY,
    tenant_id               VARCHAR(128) NOT NULL,   -- '*' = default for all tenants
    priority_label          VARCHAR(2)   NOT NULL,   -- P1 | P2 | P3 | P4
    first_response_minutes  INTEGER      NOT NULL CHECK (first_response_minutes > 0),
    warn_at_percent         SMALLINT     NOT NULL DEFAULT 80
                            CHECK (warn_at_percent BETWEEN 1 AND 99)
);

CREATE UNIQUE INDEX uq_sla_tenant_priority ON sla_policy (tenant_id, priority_label);

-- Every alert ever sent. The dedupe_key makes "notify exactly once" a
-- database guarantee rather than an application promise.
CREATE TABLE alert_log (
    id          UUID         PRIMARY KEY,
    tenant_id   VARCHAR(128) NOT NULL,
    dedupe_key  VARCHAR(200) NOT NULL,
    kind        VARCHAR(32)  NOT NULL,   -- URGENT | SLA_WARNING | SLA_BREACH | INCIDENT
    target      VARCHAR(512) NOT NULL,
    detail      TEXT,
    sent_at     TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX uq_alert_dedupe ON alert_log (dedupe_key);
CREATE INDEX idx_alert_tenant_sent ON alert_log (tenant_id, sent_at DESC);

-- Audit trail: who changed what, and when.
CREATE TABLE ticket_event (
    id         UUID         PRIMARY KEY,
    ticket_id  UUID         NOT NULL REFERENCES ticket (id) ON DELETE CASCADE,
    type       VARCHAR(32)  NOT NULL,
    actor      VARCHAR(128) NOT NULL DEFAULT 'system',
    detail     TEXT,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX idx_event_ticket ON ticket_event (ticket_id, created_at);

-- ----------------------------------------------------------- new columns --

ALTER TABLE ticket
    -- where it came from, and the channel's own id for it
    ADD COLUMN channel           VARCHAR(24)  NOT NULL DEFAULT 'API',
    ADD COLUMN external_id       VARCHAR(255),
    ADD COLUMN customer_id       VARCHAR(128),
    ADD COLUMN customer_plan     VARCHAR(24)  NOT NULL DEFAULT 'STANDARD',
    ADD COLUMN subject           VARCHAR(255),
    -- privacy: how many PII spans were masked before the text was stored/sent
    ADD COLUMN redaction_count   SMALLINT     NOT NULL DEFAULT 0,
    -- final priority after business rules, not the raw AI score
    ADD COLUMN priority          SMALLINT     CHECK (priority BETWEEN 1 AND 10),
    ADD COLUMN priority_label    VARCHAR(2),
    ADD COLUMN priority_reason   TEXT,
    ADD COLUMN needs_review      BOOLEAN      NOT NULL DEFAULT FALSE,
    -- grouping and routing
    ADD COLUMN incident_id       UUID         REFERENCES incident (id) ON DELETE SET NULL,
    ADD COLUMN assignee_id       UUID         REFERENCES agent (id) ON DELETE SET NULL,
    -- deadlines
    ADD COLUMN due_at            TIMESTAMPTZ,
    ADD COLUMN warn_at           TIMESTAMPTZ,
    ADD COLUMN first_response_at TIMESTAMPTZ,
    ADD COLUMN sla_state         VARCHAR(16)  NOT NULL DEFAULT 'PENDING',
    -- the human verdict, for measuring the AI
    ADD COLUMN human_category    VARCHAR(48),
    ADD COLUMN human_priority    SMALLINT     CHECK (human_priority BETWEEN 1 AND 10),
    ADD COLUMN reviewed_at       TIMESTAMPTZ,
    ADD COLUMN reviewed_by       VARCHAR(128);

-- The same inbound message must never become two tickets. Partial unique
-- index: channels that supply no id (plain API posts) are exempt.
CREATE UNIQUE INDEX uq_ticket_channel_external
    ON ticket (tenant_id, channel, external_id)
    WHERE external_id IS NOT NULL;

CREATE INDEX idx_ticket_sla_due   ON ticket (sla_state, due_at)
    WHERE sla_state IN ('PENDING', 'WARNED');
CREATE INDEX idx_ticket_incident  ON ticket (incident_id);
CREATE INDEX idx_ticket_priority  ON ticket (tenant_id, priority DESC);
CREATE INDEX idx_ticket_reviewed  ON ticket (tenant_id, reviewed_at)
    WHERE reviewed_at IS NOT NULL;

-- Why the model scored it the way it did — shown in the UI next to the score.
ALTER TABLE analysis ADD COLUMN reason TEXT;
