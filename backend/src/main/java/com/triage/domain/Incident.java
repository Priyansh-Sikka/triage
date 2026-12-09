package com.triage.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * A cluster of related tickets arriving close together — the signal no
 * single-message classifier can see. On-call is paged once per incident,
 * not once per ticket.
 */
@Entity
@Table(name = "incident")
@Getter
@Setter
@NoArgsConstructor
public class Incident {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private String tenantId;

    @Column(nullable = false)
    private String title;

    @Column(nullable = false)
    private String category;

    /** Normalised keyword fingerprint used to match later tickets. */
    @Column(nullable = false)
    private String signature;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private IncidentStatus status = IncidentStatus.OPEN;

    @Column(name = "ticket_count", nullable = false)
    private int ticketCount;

    @Column(name = "max_priority", nullable = false)
    private short maxPriority;

    /** True once on-call has been paged, so a growing incident pages once. */
    @Column(nullable = false)
    private boolean alerted;

    @Column(name = "opened_at", nullable = false, updatable = false)
    private Instant openedAt;

    @Column(name = "last_seen_at", nullable = false)
    private Instant lastSeenAt;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    public static Incident open(String tenantId, String title, String category, String signature) {
        Incident incident = new Incident();
        incident.tenantId = tenantId;
        incident.title = title;
        incident.category = category;
        incident.signature = signature;
        return incident;
    }

    /** Fold another ticket into this incident. */
    public void absorb(int priority, Instant at) {
        ticketCount++;
        maxPriority = (short) Math.max(maxPriority, priority);
        lastSeenAt = at;
    }

    public void resolve(Instant at) {
        status = IncidentStatus.RESOLVED;
        resolvedAt = at;
    }

    @PrePersist
    void onCreate() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        Instant now = Instant.now();
        openedAt = now;
        if (lastSeenAt == null) {
            lastSeenAt = now;
        }
    }
}
