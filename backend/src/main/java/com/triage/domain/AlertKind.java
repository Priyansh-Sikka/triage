package com.triage.domain;

/** The reason an alert went out. Half of an alert's dedupe key. */
public enum AlertKind {
    URGENT,
    SLA_WARNING,
    SLA_BREACH,
    INCIDENT
}
