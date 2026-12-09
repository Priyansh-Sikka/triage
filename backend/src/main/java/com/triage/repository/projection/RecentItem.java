package com.erdem.triage.repository.projection;

import com.erdem.triage.domain.IngestionStatus;
import java.time.Instant;
import java.util.UUID;

/** A joined view of an ingestion and its (optional) analysis for the dashboard feed. */
public interface RecentItem {
    UUID getId();

    String getTenantId();

    String getSource();

    IngestionStatus getStatus();

    Instant getCreatedAt();

    Integer getUrgencyScore();

    String getCategory();

    String getSummary();

    Boolean getFromCache();
}
