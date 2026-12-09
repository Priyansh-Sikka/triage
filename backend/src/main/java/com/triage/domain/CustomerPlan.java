package com.triage.domain;

/** Commercial tier of the customer who wrote in; feeds the priority rules. */
public enum CustomerPlan {
    FREE,
    STANDARD,
    PREMIUM,
    ENTERPRISE;

    /** Priority bump applied by {@code PriorityPolicy}. */
    public int priorityBoost() {
        return switch (this) {
            case ENTERPRISE -> 2;
            case PREMIUM -> 1;
            case STANDARD, FREE -> 0;
        };
    }
}
