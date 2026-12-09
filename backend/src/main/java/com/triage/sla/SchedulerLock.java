package com.triage.sla;

import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * A cross-instance mutex built on a Postgres session-level advisory lock.
 *
 * <p>Needed because {@code @Scheduled} fires on every instance. Without a lock,
 * three instances behind a load balancer each sweep the overdue tickets every
 * minute. The alert_log unique index would still stop duplicate e-mails, but
 * the work would be done three times for nothing.
 *
 * <p>An advisory lock is used rather than a lock table because Postgres frees
 * it automatically when the session ends — an instance that is killed
 * mid-sweep cannot wedge the job for everyone else.
 */
@Component
public class SchedulerLock {

    /** Arbitrary but stable key; only this application uses it. */
    private static final long SLA_SWEEP_KEY = 8_714_233_091L;

    private final EntityManager entityManager;

    public SchedulerLock(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    /**
     * Run {@code task} only if this instance wins the lock; otherwise do
     * nothing and let the winner get on with it.
     *
     * @return true if the task ran here
     */
    @Transactional
    public boolean runExclusively(Runnable task) {
        Boolean acquired = (Boolean) entityManager
                .createNativeQuery("select pg_try_advisory_xact_lock(:key)")
                .setParameter("key", SLA_SWEEP_KEY)
                .getSingleResult();

        if (!Boolean.TRUE.equals(acquired)) {
            return false;
        }
        task.run();
        return true;
    }
}
