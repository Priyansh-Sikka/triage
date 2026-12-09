package com.triage.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Audit trail entry: what happened to a ticket, who did it, when. */
@Entity
@Table(name = "ticket_event")
@Getter
@Setter
@NoArgsConstructor
public class TicketEvent {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ticket_id", nullable = false, updatable = false)
    private Ticket ticket;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TicketEventType type;

    @Column(nullable = false)
    private String actor = "system";

    private String detail;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public static TicketEvent of(Ticket ticket, TicketEventType type, String actor, String detail) {
        TicketEvent event = new TicketEvent();
        event.ticket = ticket;
        event.type = type;
        event.actor = actor == null ? "system" : actor;
        event.detail = detail != null && detail.length() > 2000 ? detail.substring(0, 2000) : detail;
        return event;
    }

    @PrePersist
    void onCreate() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        createdAt = Instant.now();
    }
}
