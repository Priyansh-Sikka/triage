-- action_execution recorded webhook/e-mail outcomes; alert_log now records the
-- same thing plus the dedupe key that makes "notify once" enforceable. Two
-- audit tables for one concept is one too many.
DROP TABLE IF EXISTS action_execution;

-- Column types the JPA mapping actually declares.
--
-- V1 declared urgency_score SMALLINT while the entity maps a Java int, which
-- Hibernate reads as INTEGER. With ddl-auto: validate that is a startup
-- failure, not a warning — the application could not boot against a real
-- database. Caught by the first integration test to run against Postgres
-- rather than against a mock.
--
-- SMALLINT is kept where the entity genuinely uses a short (redaction_count,
-- max_priority, warn_at_percent); widened where it does not.
ALTER TABLE analysis ALTER COLUMN urgency_score TYPE INTEGER;
ALTER TABLE ticket   ALTER COLUMN priority       TYPE INTEGER;
ALTER TABLE ticket   ALTER COLUMN human_priority TYPE INTEGER;
