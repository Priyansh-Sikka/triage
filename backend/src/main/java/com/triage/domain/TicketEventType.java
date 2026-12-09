package com.triage.domain;

public enum TicketEventType {
    CREATED,
    TRIAGED,
    ASSIGNED,
    INCIDENT_LINKED,
    SLA_WARNED,
    SLA_BREACHED,
    RESPONDED,
    CORRECTED,
    RESOLVED
}
