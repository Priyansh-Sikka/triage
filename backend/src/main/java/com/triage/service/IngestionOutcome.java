package com.erdem.triage.service;

import com.erdem.triage.domain.Category;
import java.util.UUID;

/** What the caller gets back after a single item is triaged end to end. */
public record IngestionOutcome(
        UUID ingestionId,
        UUID analysisId,
        int urgencyScore,
        Category category,
        String summary,
        boolean fromCache,
        boolean actionsTriggered) {}
