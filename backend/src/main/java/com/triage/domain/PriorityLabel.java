package com.triage.domain;

/** The human-facing band a 1-10 priority score maps onto. */
public enum PriorityLabel {
    P1,
    P2,
    P3,
    P4;

    public static PriorityLabel of(int priority) {
        if (priority >= 9) return P1;
        if (priority >= 7) return P2;
        if (priority >= 4) return P3;
        return P4;
    }
}
