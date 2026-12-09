-- action_execution recorded webhook/e-mail outcomes; alert_log now records the
-- same thing plus the dedupe key that makes "notify once" enforceable. Two
-- audit tables for one concept is one too many.
DROP TABLE IF EXISTS action_execution;
