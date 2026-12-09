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
 * One alert that went out. {@code dedupeKey} is uniquely indexed, so
 * "notify exactly once" is enforced by Postgres rather than by a check in
 * application code that two instances could race through.
 */
@Entity
@Table(name = "alert_log")
@Getter
@Setter
@NoArgsConstructor
public class AlertLog {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private String tenantId;

    @Column(name = "dedupe_key", nullable = false, updatable = false)
    private String dedupeKey;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AlertKind kind;

    @Column(nullable = false)
    private String target;

    private String detail;

    @Column(name = "sent_at", nullable = false, updatable = false)
    private Instant sentAt;

    public static AlertLog of(String tenantId, AlertKind kind, String subjectId, String target, String detail) {
        AlertLog log = new AlertLog();
        log.tenantId = tenantId;
        log.kind = kind;
        log.dedupeKey = dedupeKey(kind, subjectId);
        log.target = target;
        log.detail = detail != null && detail.length() > 1000 ? detail.substring(0, 1000) : detail;
        return log;
    }

    public static String dedupeKey(AlertKind kind, String subjectId) {
        return kind.name() + ':' + subjectId;
    }

    @PrePersist
    void onCreate() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        sentAt = Instant.now();
    }
}
