package com.erdem.triage.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** The structured output the AI agent produced for one ingestion. */
@Entity
@Table(name = "analysis")
@Getter
@Setter
@NoArgsConstructor
public class Analysis {

    @Id
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ingestion_id", nullable = false, updatable = false)
    private Ingestion ingestion;

    @Column(name = "urgency_score", nullable = false)
    private int urgencyScore;

    @Column(nullable = false)
    private String category;

    @Column(nullable = false)
    private String summary;

    @Column(nullable = false)
    private String model;

    @Column(name = "from_cache", nullable = false)
    private boolean fromCache;

    @Column(name = "latency_ms")
    private Integer latencyMs;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public static Analysis of(
            Ingestion ingestion,
            int urgencyScore,
            String category,
            String summary,
            String model,
            boolean fromCache,
            Integer latencyMs) {
        Analysis analysis = new Analysis();
        analysis.ingestion = ingestion;
        analysis.urgencyScore = urgencyScore;
        analysis.category = category;
        analysis.summary = summary;
        analysis.model = model;
        analysis.fromCache = fromCache;
        analysis.latencyMs = latencyMs;
        return analysis;
    }

    @PrePersist
    void onCreate() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        createdAt = Instant.now();
    }
}
