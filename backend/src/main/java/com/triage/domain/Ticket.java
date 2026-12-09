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
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * One customer message that a human may have to deal with, whatever channel it
 * arrived on. The stored {@code content} is always the redacted text — the raw
 * message with PII in it is never persisted.
 */
@Entity
@Table(name = "ticket")
@Getter
@Setter
@NoArgsConstructor
public class Ticket {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private String tenantId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Channel channel = Channel.API;

    /** The channel's own id for this message (e-mail Message-ID, Twilio SID…). */
    @Column(name = "external_id")
    private String externalId;

    @Column(name = "customer_id")
    private String customerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "customer_plan", nullable = false)
    private CustomerPlan customerPlan = CustomerPlan.STANDARD;

    private String subject;

    /** Legacy column name; holds the **redacted** message body. */
    @Column(name = "raw_content", nullable = false)
    private String content;

    @Column(name = "content_hash", nullable = false)
    private String contentHash;

    @Column(name = "redaction_count", nullable = false)
    private short redactionCount;

    private String source;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TicketStatus status = TicketStatus.RECEIVED;

    // ---------------------------------------------------------- priority --

    /** Final 1-10 priority after business rules, not the raw model score. */
    @Column(name = "priority")
    private Integer priority;

    @Enumerated(EnumType.STRING)
    @Column(name = "priority_label")
    private PriorityLabel priorityLabel;

    @Column(name = "priority_reason")
    private String priorityReason;

    @Column(name = "needs_review", nullable = false)
    private boolean needsReview;

    // ------------------------------------------------ grouping & routing --

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "incident_id")
    private Incident incident;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assignee_id")
    private Agent assignee;

    // --------------------------------------------------------- deadlines --

    @Column(name = "due_at")
    private Instant dueAt;

    @Column(name = "warn_at")
    private Instant warnAt;

    @Column(name = "first_response_at")
    private Instant firstResponseAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "sla_state", nullable = false)
    private SlaState slaState = SlaState.PENDING;

    // ------------------------------------------------------ human verdict --

    @Column(name = "human_category")
    private String humanCategory;

    @Column(name = "human_priority")
    private Integer humanPriority;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "reviewed_by")
    private String reviewedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public static Ticket create(
            String tenantId,
            Channel channel,
            String externalId,
            String customerId,
            CustomerPlan plan,
            String subject,
            String redactedContent,
            String contentHash,
            int redactionCount,
            String source) {
        Ticket ticket = new Ticket();
        ticket.tenantId = tenantId;
        ticket.channel = channel;
        ticket.externalId = externalId;
        ticket.customerId = customerId;
        ticket.customerPlan = plan != null ? plan : CustomerPlan.STANDARD;
        ticket.subject = subject;
        ticket.content = redactedContent;
        ticket.contentHash = contentHash;
        ticket.redactionCount = (short) Math.min(redactionCount, Short.MAX_VALUE);
        ticket.source = source;
        return ticket;
    }

    /** Record the first human reply; stops the SLA clock. */
    public void markResponded(Instant at) {
        if (firstResponseAt == null) {
            firstResponseAt = at;
            if (slaState != SlaState.BREACHED) {
                slaState = SlaState.MET;
            }
        }
    }

    public boolean isUrgent(int threshold) {
        return priority != null && priority >= threshold;
    }

    @PrePersist
    void onCreate() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }
}
