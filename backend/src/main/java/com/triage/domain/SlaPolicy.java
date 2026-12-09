package com.triage.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** How long a priority band has to get its first response. */
@Entity
@Table(name = "sla_policy")
@Getter
@Setter
@NoArgsConstructor
public class SlaPolicy {

    /** Tenant id meaning "the default, for every tenant without its own row". */
    public static final String DEFAULT_TENANT = "*";

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private String tenantId;

    @Enumerated(EnumType.STRING)
    @Column(name = "priority_label", nullable = false)
    private PriorityLabel priorityLabel;

    @Column(name = "first_response_minutes", nullable = false)
    private int firstResponseMinutes;

    @Column(name = "warn_at_percent", nullable = false)
    private short warnAtPercent = 80;

    public Instant dueFrom(Instant start) {
        return start.plus(Duration.ofMinutes(firstResponseMinutes));
    }

    /** When to nudge the assignee — a fraction of the way to the deadline. */
    public Instant warnFrom(Instant start) {
        long warnMinutes = Math.max(1, Math.round(firstResponseMinutes * (warnAtPercent / 100.0)));
        return start.plus(Duration.ofMinutes(warnMinutes));
    }

    @PrePersist
    void onCreate() {
        if (id == null) {
            id = UUID.randomUUID();
        }
    }
}
