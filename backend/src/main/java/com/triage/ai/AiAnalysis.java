package com.erdem.triage.ai;

import com.erdem.triage.domain.Category;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;

/**
 * The exact JSON shape the model is forced to return (Spring AI's
 * BeanOutputConverter derives a JSON schema from this record and its
 * descriptions, so the output is always parseable structured data).
 */
public record AiAnalysis(
        @JsonPropertyDescription(
                "Urgency from 1 (trivial, no rush) to 10 (critical, needs immediate human action).")
        int urgencyScore,
        @JsonPropertyDescription("The single best-fitting category for this item.")
        Category category,
        @JsonPropertyDescription(
                "A neutral, factual one-or-two sentence summary of what the item is about and what it needs.")
        String summary) {}
