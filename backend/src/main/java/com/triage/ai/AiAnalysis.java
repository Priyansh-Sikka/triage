package com.triage.ai;

import com.triage.domain.Category;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;

/**
 * The exact JSON shape the model is forced to return. Spring AI's
 * BeanOutputConverter derives a JSON schema from this record and these
 * descriptions, so the model cannot hand back something unparseable.
 */
public record AiAnalysis(
        @JsonPropertyDescription(
                "Urgency from 1 (trivial, no rush) to 10 (critical, needs immediate human action), "
                        + "judged by business impact rather than by how upset the writer sounds.")
        int urgencyScore,
        @JsonPropertyDescription("The single best-fitting category for this item.")
        Category category,
        @JsonPropertyDescription(
                "A neutral, factual one-or-two sentence summary of what the item is about and what it needs.")
        String summary,
        @JsonPropertyDescription(
                "One short line justifying the urgency score, citing the concrete detail that drove it.")
        String reason) {}
