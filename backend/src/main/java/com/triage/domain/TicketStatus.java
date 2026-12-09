package com.triage.domain;

/** Lifecycle of a ticket as it moves through triage. */
public enum TicketStatus {
    /** Stored, not yet triaged. */
    RECEIVED,
    /** Triaged by the AI + business rules. */
    ANALYZED,
    /** Triaged and an automated alert was fired. */
    ACTIONED,
    /** Closed by a human. */
    RESOLVED,
    /** Triage failed; parked for a human. */
    FAILED
}
