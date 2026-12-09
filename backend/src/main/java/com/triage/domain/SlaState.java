package com.triage.domain;

/** Where a ticket stands against its first-response deadline. */
public enum SlaState {
    /** Clock running, nothing sent. */
    PENDING,
    /** Past the warning threshold; the assignee has been nudged. */
    WARNED,
    /** Deadline missed; escalated to the team lead. */
    BREACHED,
    /** A human responded in time. */
    MET
}
