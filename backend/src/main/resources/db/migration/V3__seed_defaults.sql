-- Default SLA bands, applied to any tenant without its own policy row.
-- P1 15 minutes, P2 1 hour, P3 1 day, P4 3 days; warn at 80% of the budget.
INSERT INTO sla_policy (id, tenant_id, priority_label, first_response_minutes, warn_at_percent)
VALUES
    (gen_random_uuid(), '*', 'P1',    15, 80),
    (gen_random_uuid(), '*', 'P2',    60, 80),
    (gen_random_uuid(), '*', 'P3',  1440, 80),
    (gen_random_uuid(), '*', 'P4',  4320, 80);
