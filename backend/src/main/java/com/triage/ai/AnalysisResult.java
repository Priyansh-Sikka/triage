package com.erdem.triage.ai;

import com.erdem.triage.domain.Category;

/**
 * The outcome of analysing one item: the AI's structured judgement plus the
 * metadata the pipeline records (which model ran, whether the answer was a
 * cache hit, and how long the model call took).
 */
public record AnalysisResult(
        int urgencyScore,
        Category category,
        String summary,
        String model,
        boolean fromCache,
        int latencyMs) {}
