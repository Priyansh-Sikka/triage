package com.erdem.triage.api.dto;

import com.erdem.triage.domain.IngestionStatus;
import com.erdem.triage.repository.projection.RecentItem;
import java.time.Instant;
import java.util.UUID;

public record RecentItemView(
        UUID id,
        String source,
        IngestionStatus status,
        Instant createdAt,
        Integer urgencyScore,
        String category,
        String summary,
        Boolean fromCache) {

    public static RecentItemView from(RecentItem item) {
        return new RecentItemView(
                item.getId(),
                item.getSource(),
                item.getStatus(),
                item.getCreatedAt(),
                item.getUrgencyScore(),
                item.getCategory(),
                item.getSummary(),
                item.getFromCache());
    }
}
